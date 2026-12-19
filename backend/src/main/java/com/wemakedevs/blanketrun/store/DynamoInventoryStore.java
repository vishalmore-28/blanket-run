package com.wemakedevs.blanketrun.store;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.wemakedevs.blanketrun.aws.AwsClientConfig;
import com.wemakedevs.blanketrun.exception.BadRequestException;
import com.wemakedevs.blanketrun.exception.ConcurrentClaimException;
import com.wemakedevs.blanketrun.exception.ResourceNotFoundException;
import com.wemakedevs.blanketrun.model.BundleStatus;
import com.wemakedevs.blanketrun.model.ClaimStatus;
import com.wemakedevs.blanketrun.model.CollectionPoint;
import com.wemakedevs.blanketrun.model.DonationBundle;
import com.wemakedevs.blanketrun.model.Shelter;
import com.wemakedevs.blanketrun.model.StockLedgerEntry;
import com.wemakedevs.blanketrun.model.UrgencyLevel;
import com.wemakedevs.blanketrun.model.Volunteer;
import com.wemakedevs.blanketrun.model.VolunteerAvailability;
import com.wemakedevs.blanketrun.model.VolunteerClaim;
import jakarta.annotation.PostConstruct;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;

import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Repository
@Profile("aws")
public class DynamoInventoryStore implements InventoryStore {

    private final AwsClientConfig aws;
    private final ObjectMapper mapper;
    private final String tableName;

    public DynamoInventoryStore(
            AwsClientConfig aws,
            ObjectMapper mapper,
            @Value("${app.aws.dynamo-table}") String tableName
    ) {
        this.aws = aws;
        this.mapper = mapper;
        this.tableName = tableName;
    }

    @PostConstruct
    public void ensureTableExists() {
        ObjectNode desc = mapper.createObjectNode().put("TableName", tableName);
        HttpResponse<byte[]> resp = callDynamoRaw("DescribeTable", desc);
        if (resp.statusCode() == 200) {
            return;
        }
        String errBody = new String(resp.body(), StandardCharsets.UTF_8);
        if (!errBody.contains("ResourceNotFoundException")) {
            throw new IllegalStateException("DynamoDB DescribeTable failed (HTTP " + resp.statusCode() + "): " + errBody);
        }
        ObjectNode create = mapper.createObjectNode();
        create.put("TableName", tableName);
        create.put("BillingMode", "PAY_PER_REQUEST");
        var attrs = create.putArray("AttributeDefinitions");
        attrs.addObject().put("AttributeName", "PK").put("AttributeType", "S");
        attrs.addObject().put("AttributeName", "SK").put("AttributeType", "S");
        var keys = create.putArray("KeySchema");
        keys.addObject().put("AttributeName", "PK").put("KeyType", "HASH");
        keys.addObject().put("AttributeName", "SK").put("KeyType", "RANGE");
        callDynamoChecked("CreateTable", create);
    }

    @Override
    public String storageBackendName() {
        return "Amazon DynamoDB (ConditionalCheckExpression Optimistic Locking)";
    }

    private HttpResponse<byte[]> callDynamoRaw(String action, ObjectNode payload) {
        try {
            byte[] body = mapper.writeValueAsBytes(payload);
            return aws.signedRequest(
                    "dynamodb",
                    "POST",
                    "/",
                    Map.of(
                            "Content-Type", "application/x-amz-json-1.0",
                            "X-Amz-Target", "DynamoDB_20120810." + action
                    ),
                    body
            );
        } catch (Exception e) {
            throw new IllegalStateException("DynamoDB call failed: " + action, e);
        }
    }

    private HttpResponse<byte[]> callDynamoChecked(String action, ObjectNode payload) {
        HttpResponse<byte[]> resp = callDynamoRaw(action, payload);
        if (resp.statusCode() != 200) {
            throw new IllegalStateException("DynamoDB " + action + " failed with HTTP "
                    + resp.statusCode() + ": " + new String(resp.body(), StandardCharsets.UTF_8));
        }
        return resp;
    }

    private List<JsonNode> queryPartition(String pk) {
        ObjectNode req = mapper.createObjectNode();
        req.put("TableName", tableName);
        req.put("KeyConditionExpression", "PK = :pk");
        req.putObject("ExpressionAttributeValues").putObject(":pk").put("S", pk);
        HttpResponse<byte[]> resp = callDynamoChecked("Query", req);
        try {
            JsonNode root = mapper.readTree(resp.body());
            List<JsonNode> list = new ArrayList<>();
            if (root.has("Items")) {
                root.get("Items").forEach(list::add);
            }
            return list;
        } catch (Exception e) {
            throw new IllegalStateException("Failed parsing DynamoDB Query response", e);
        }
    }

    private Optional<JsonNode> getItem(String pk, String sk) {
        ObjectNode req = mapper.createObjectNode();
        req.put("TableName", tableName);
        req.put("ConsistentRead", true);
        ObjectNode key = req.putObject("Key");
        key.putObject("PK").put("S", pk);
        key.putObject("SK").put("S", sk);
        HttpResponse<byte[]> resp = callDynamoChecked("GetItem", req);
        try {
            JsonNode root = mapper.readTree(resp.body());
            if (!root.has("Item")) return Optional.empty();
            return Optional.of(root.get("Item"));
        } catch (Exception e) {
            throw new IllegalStateException("Failed parsing DynamoDB GetItem response", e);
        }
    }

    @Override
    public List<CollectionPoint> findAllCollectionPoints() {
        return queryPartition("POINT").stream().map(this::toCollectionPoint).toList();
    }

    @Override
    public CollectionPoint saveCollectionPoint(CollectionPoint point) {
        ObjectNode req = mapper.createObjectNode().put("TableName", tableName);
        ObjectNode item = req.putObject("Item");
        putS(item, "PK", "POINT");
        putS(item, "SK", point.getId());
        putS(item, "name", point.getName());
        putS(item, "zone", point.getZone());
        putS(item, "address", point.getAddress());
        putS(item, "volunteerLead", point.getVolunteerLead());
        putS(item, "openHours", point.getOpenHours());
        putS(item, "latitude", Double.toString(point.getLatitude()));
        putS(item, "longitude", Double.toString(point.getLongitude()));
        callDynamoChecked("PutItem", req);
        return point;
    }

    @Override
    public List<DonationBundle> findAllBundles() {
        return queryPartition("BUNDLE").stream().map(this::toBundle).toList();
    }

    @Override
    public Optional<DonationBundle> findBundleById(String id) {
        return getItem("BUNDLE", id).map(this::toBundle);
    }

    @Override
    public DonationBundle saveBundle(DonationBundle bundle) {
        ObjectNode req = mapper.createObjectNode().put("TableName", tableName);
        ObjectNode item = req.putObject("Item");
        putS(item, "PK", "BUNDLE");
        putS(item, "SK", bundle.getId());
        putS(item, "collectionPointId", bundle.getCollectionPointId());
        putS(item, "title", bundle.getTitle());
        putN(item, "blanketCount", bundle.getBlanketCount());
        putN(item, "jacketCount", bundle.getJacketCount());
        putN(item, "thermalCount", bundle.getThermalCount());
        putS(item, "status", bundle.getStatus().name());
        putS(item, "claimedByVolunteer", bundle.getClaimedByVolunteer());
        putS(item, "targetShelterId", bundle.getTargetShelterId());
        putN(item, "version", bundle.getVersion());
        putS(item, "updatedAt", bundle.getUpdatedAt() != null ? bundle.getUpdatedAt().toString() : Instant.now().toString());
        callDynamoChecked("PutItem", req);
        return bundle;
    }

    @Override
    public DonationBundle atomicTransitionBundle(
            String bundleId,
            long expectedVersion,
            BundleStatus expectedStatus,
            BundleStatus newStatus,
            String claimedByVolunteer,
            String targetShelterId
    ) {
        ObjectNode req = mapper.createObjectNode().put("TableName", tableName);
        ObjectNode key = req.putObject("Key");
        key.putObject("PK").put("S", "BUNDLE");
        key.putObject("SK").put("S", bundleId);
        req.put("UpdateExpression", "SET #st = :newStatus, claimedByVolunteer = :vol, targetShelterId = :sh, updatedAt = :ts, #ver = :nextVer");
        req.put("ConditionExpression", "#ver = :expectedVer AND #st = :expectedStatus");
        req.putObject("ExpressionAttributeNames").put("#st", "status").put("#ver", "version");
        ObjectNode vals = req.putObject("ExpressionAttributeValues");
        putS(vals, ":newStatus", newStatus.name());
        putS(vals, ":vol", claimedByVolunteer);
        putS(vals, ":sh", targetShelterId);
        putS(vals, ":ts", Instant.now().toString());
        putN(vals, ":nextVer", expectedVersion + 1);
        putN(vals, ":expectedVer", expectedVersion);
        putS(vals, ":expectedStatus", expectedStatus.name());

        HttpResponse<byte[]> resp = callDynamoRaw("UpdateItem", req);
        if (resp.statusCode() != 200) {
            String bodyStr = new String(resp.body(), StandardCharsets.UTF_8);
            if (bodyStr.contains("ConditionalCheckFailedException")) {
                throwConflict(bundleId, expectedVersion);
            }
            throw new IllegalStateException("DynamoDB UpdateItem error: " + bodyStr);
        }
        return findBundleById(bundleId)
                .orElseThrow(() -> new ResourceNotFoundException("Bundle not found after update: " + bundleId));
    }

    @Override
    public DonationBundle atomicSplitDecrement(
            String bundleId,
            long expectedVersion,
            int claimBlankets,
            int claimJackets
    ) {
        ObjectNode req = mapper.createObjectNode().put("TableName", tableName);
        ObjectNode key = req.putObject("Key");
        key.putObject("PK").put("S", "BUNDLE");
        key.putObject("SK").put("S", bundleId);
        req.put("UpdateExpression", "SET blanketCount = blanketCount - :cb, jacketCount = jacketCount - :cj, updatedAt = :ts, #ver = :nextVer");
        req.put("ConditionExpression", "#ver = :expectedVer AND #st = :avail AND blanketCount >= :cb AND jacketCount >= :cj");
        req.putObject("ExpressionAttributeNames").put("#st", "status").put("#ver", "version");
        ObjectNode vals = req.putObject("ExpressionAttributeValues");
        putN(vals, ":cb", claimBlankets);
        putN(vals, ":cj", claimJackets);
        putS(vals, ":ts", Instant.now().toString());
        putN(vals, ":nextVer", expectedVersion + 1);
        putN(vals, ":expectedVer", expectedVersion);
        putS(vals, ":avail", BundleStatus.AVAILABLE.name());

        HttpResponse<byte[]> resp = callDynamoRaw("UpdateItem", req);
        if (resp.statusCode() != 200) {
            String bodyStr = new String(resp.body(), StandardCharsets.UTF_8);
            if (bodyStr.contains("ConditionalCheckFailedException")) {
                DonationBundle latest = findBundleById(bundleId)
                        .orElseThrow(() -> new ResourceNotFoundException("Bundle not found: " + bundleId));
                if (latest.getVersion() == expectedVersion && latest.getStatus() == BundleStatus.AVAILABLE) {
                    throw new BadRequestException("Requested split exceeds remaining stock.");
                }
                throwConflict(bundleId, expectedVersion);
            }
            throw new IllegalStateException("DynamoDB split UpdateItem error: " + bodyStr);
        }
        return findBundleById(bundleId)
                .orElseThrow(() -> new ResourceNotFoundException("Bundle not found after split: " + bundleId));
    }

    private void throwConflict(String bundleId, long expectedVersion) {
        DonationBundle latest = findBundleById(bundleId)
                .orElseThrow(() -> new ResourceNotFoundException("Bundle not found: " + bundleId));
        String holder = latest.getClaimedByVolunteer() != null && !latest.getClaimedByVolunteer().isBlank()
                ? latest.getClaimedByVolunteer() : "another volunteer";
        throw new ConcurrentClaimException(
                "Stock changed before your request! Bundle '" + latest.getTitle()
                        + "' is now " + latest.getStatus() + " (assigned to " + holder + ").",
                bundleId, expectedVersion, latest.getVersion(), holder
        );
    }

    @Override
    public List<Shelter> findAllShelters() {
        return queryPartition("SHELTER").stream().map(this::toShelter).toList();
    }

    @Override
    public Optional<Shelter> findShelterById(String id) {
        return getItem("SHELTER", id).map(this::toShelter);
    }

    @Override
    public Shelter saveShelter(Shelter shelter) {
        ObjectNode req = mapper.createObjectNode().put("TableName", tableName);
        ObjectNode item = req.putObject("Item");
        putS(item, "PK", "SHELTER");
        putS(item, "SK", shelter.getId());
        putS(item, "name", shelter.getName());
        putS(item, "zone", shelter.getZone());
        putS(item, "contactPhone", shelter.getContactPhone());
        putN(item, "blanketsNeeded", shelter.getBlanketsNeeded());
        putN(item, "jacketsNeeded", shelter.getJacketsNeeded());
        putN(item, "blanketsFulfilled", shelter.getBlanketsFulfilled());
        putN(item, "jacketsFulfilled", shelter.getJacketsFulfilled());
        putS(item, "urgency", shelter.getUrgency().name());
        putS(item, "notes", shelter.getNotes());
        putS(item, "latitude", Double.toString(shelter.getLatitude()));
        putS(item, "longitude", Double.toString(shelter.getLongitude()));
        putS(item, "updatedAt", shelter.getUpdatedAt() != null ? shelter.getUpdatedAt().toString() : Instant.now().toString());
        callDynamoChecked("PutItem", req);
        return shelter;
    }

    @Override
    public List<Volunteer> findAllVolunteers() {
        return queryPartition("VOLUNTEER").stream().map(this::toVolunteer).toList();
    }

    @Override
    public Optional<Volunteer> findVolunteerById(String id) {
        return getItem("VOLUNTEER", id).map(this::toVolunteer);
    }

    @Override
    public Volunteer saveVolunteer(Volunteer volunteer) {
        ObjectNode req = mapper.createObjectNode().put("TableName", tableName);
        ObjectNode item = req.putObject("Item");
        putS(item, "PK", "VOLUNTEER");
        putS(item, "SK", volunteer.getId());
        putS(item, "name", volunteer.getName());
        putS(item, "zone", volunteer.getZone());
        putS(item, "vehicleType", volunteer.getVehicleType());
        putS(item, "availability", volunteer.getAvailability().name());
        putS(item, "createdAt", volunteer.getCreatedAt().toString());
        putS(item, "updatedAt", volunteer.getUpdatedAt().toString());
        callDynamoChecked("PutItem", req);
        return volunteer;
    }

    @Override
    public List<VolunteerClaim> findAllClaims() {
        return queryPartition("CLAIM").stream().map(this::toClaim).toList();
    }

    @Override
    public Optional<VolunteerClaim> findClaimById(String id) {
        return getItem("CLAIM", id).map(this::toClaim);
    }

    @Override
    public VolunteerClaim saveClaim(VolunteerClaim claim) {
        ObjectNode req = mapper.createObjectNode().put("TableName", tableName);
        ObjectNode item = req.putObject("Item");
        putS(item, "PK", "CLAIM");
        putS(item, "SK", claim.getId());
        putS(item, "bundleId", claim.getBundleId());
        putS(item, "collectionPointId", claim.getCollectionPointId());
        putS(item, "volunteerName", claim.getVolunteerName());
        putS(item, "shelterId", claim.getShelterId());
        putS(item, "status", claim.getStatus().name());
        putN(item, "blanketsCount", claim.getBlanketsCount());
        putN(item, "jacketsCount", claim.getJacketsCount());
        putN(item, "thermalsCount", claim.getThermalsCount());
        putS(item, "alertReason", claim.getAlertReason());
        putS(item, "suggestedShelterId", claim.getSuggestedShelterId());
        putS(item, "suggestedShelterName", claim.getSuggestedShelterName());
        putS(item, "proofKey", claim.getProofKey());
        putS(item, "proofFilename", claim.getProofFilename());
        putS(item, "proofContentType", claim.getProofContentType());
        putN(item, "proofSizeBytes", claim.getProofSizeBytes());
        putS(item, "verifiedByAdmin", Boolean.toString(claim.isVerifiedByAdmin()));
        putS(item, "verifiedBy", claim.getVerifiedBy());
        putS(item, "verifiedAt", claim.getVerifiedAt() != null ? claim.getVerifiedAt().toString() : "");
        putS(item, "createdAt", claim.getCreatedAt().toString());
        putS(item, "updatedAt", claim.getUpdatedAt().toString());
        callDynamoChecked("PutItem", req);
        return claim;
    }

    @Override
    public List<StockLedgerEntry> findAllLedgerEntries() {
        return queryPartition("LEDGER").stream().map(this::toLedger).toList();
    }

    @Override
    public StockLedgerEntry saveLedgerEntry(StockLedgerEntry entry) {
        ObjectNode req = mapper.createObjectNode().put("TableName", tableName);
        ObjectNode item = req.putObject("Item");
        putS(item, "PK", "LEDGER");
        putS(item, "SK", entry.getId());
        putS(item, "action", entry.getAction());
        putS(item, "bundleId", entry.getBundleId());
        putS(item, "shelterId", entry.getShelterId());
        putS(item, "actor", entry.getActor());
        putN(item, "blanketsDelta", entry.getBlanketsDelta());
        putN(item, "jacketsDelta", entry.getJacketsDelta());
        putN(item, "lockVersion", entry.getLockVersion());
        putS(item, "detail", entry.getDetail());
        putS(item, "timestamp", entry.getTimestamp().toString());
        callDynamoChecked("PutItem", req);
        return entry;
    }

    @Override
    public void clearAllForReset() {
        for (String pk : List.of("POINT", "BUNDLE", "SHELTER", "VOLUNTEER", "CLAIM", "LEDGER")) {
            for (JsonNode item : queryPartition(pk)) {
                ObjectNode req = mapper.createObjectNode().put("TableName", tableName);
                ObjectNode key = req.putObject("Key");
                key.putObject("PK").put("S", pk);
                key.putObject("SK").put("S", str(item, "SK"));
                callDynamoChecked("DeleteItem", req);
            }
        }
    }

    private CollectionPoint toCollectionPoint(JsonNode m) {
        return new CollectionPoint(
                str(m, "SK"), str(m, "name"), str(m, "zone"),
                str(m, "address"), str(m, "volunteerLead"), str(m, "openHours"),
                dbl(m, "latitude"), dbl(m, "longitude")
        );
    }

    private DonationBundle toBundle(JsonNode m) {
        String claimed = str(m, "claimedByVolunteer");
        String target = str(m, "targetShelterId");
        return new DonationBundle(
                str(m, "SK"), str(m, "collectionPointId"), str(m, "title"),
                num(m, "blanketCount"), num(m, "jacketCount"), num(m, "thermalCount"),
                BundleStatus.valueOf(str(m, "status")),
                claimed.isBlank() ? null : claimed,
                target.isBlank() ? null : target,
                longNum(m, "version"),
                Instant.parse(str(m, "updatedAt"))
        );
    }

    private Shelter toShelter(JsonNode m) {
        return new Shelter(
                str(m, "SK"), str(m, "name"), str(m, "zone"), str(m, "contactPhone"),
                num(m, "blanketsNeeded"), num(m, "jacketsNeeded"),
                num(m, "blanketsFulfilled"), num(m, "jacketsFulfilled"),
                UrgencyLevel.valueOf(str(m, "urgency")), str(m, "notes"),
                dbl(m, "latitude"), dbl(m, "longitude"),
                Instant.parse(str(m, "updatedAt"))
        );
    }

    private Volunteer toVolunteer(JsonNode m) {
        return new Volunteer(
                str(m, "SK"),
                str(m, "name"),
                str(m, "zone"),
                str(m, "vehicleType"),
                VolunteerAvailability.valueOf(str(m, "availability")),
                Instant.parse(str(m, "createdAt")),
                Instant.parse(str(m, "updatedAt"))
        );
    }

    private VolunteerClaim toClaim(JsonNode m) {
        String reason = str(m, "alertReason");
        String sugId = str(m, "suggestedShelterId");
        String sugName = str(m, "suggestedShelterName");
        String proof = str(m, "proofKey");
        VolunteerClaim c = new VolunteerClaim(
                str(m, "SK"), str(m, "bundleId"), str(m, "collectionPointId"),
                str(m, "volunteerName"), str(m, "shelterId"),
                ClaimStatus.valueOf(str(m, "status")),
                num(m, "blanketsCount"), num(m, "jacketsCount"), num(m, "thermalsCount"),
                reason.isBlank() ? null : reason,
                sugId.isBlank() ? null : sugId,
                sugName.isBlank() ? null : sugName,
                proof.isBlank() ? null : proof,
                Instant.parse(str(m, "createdAt")), Instant.parse(str(m, "updatedAt"))
        );
        String pf = str(m, "proofFilename");
        String pct = str(m, "proofContentType");
        String vb = str(m, "verifiedBy");
        String va = str(m, "verifiedAt");
        c.setProofFilename(pf.isBlank() ? null : pf);
        c.setProofContentType(pct.isBlank() ? null : pct);
        c.setProofSizeBytes(longNum(m, "proofSizeBytes"));
        c.setVerifiedByAdmin("true".equalsIgnoreCase(str(m, "verifiedByAdmin")));
        c.setVerifiedBy(vb.isBlank() ? null : vb);
        if (!va.isBlank()) {
            c.setVerifiedAt(Instant.parse(va));
        }
        return c;
    }

    private StockLedgerEntry toLedger(JsonNode m) {
        return new StockLedgerEntry(
                str(m, "SK"), str(m, "action"), str(m, "bundleId"),
                str(m, "shelterId"), str(m, "actor"),
                num(m, "blanketsDelta"), num(m, "jacketsDelta"),
                longNum(m, "lockVersion"), str(m, "detail"),
                Instant.parse(str(m, "timestamp"))
        );
    }

    private static void putS(ObjectNode node, String key, String val) {
        node.putObject(key).put("S", val == null ? "" : val);
    }

    private static void putN(ObjectNode node, String key, long val) {
        node.putObject(key).put("N", Long.toString(val));
    }

    private static String str(JsonNode m, String key) {
        return m.has(key) && m.get(key).has("S") ? m.get(key).get("S").asText("") : "";
    }

    private static int num(JsonNode m, String key) {
        return m.has(key) && m.get(key).has("N") ? Integer.parseInt(m.get(key).get("N").asText("0")) : 0;
    }

    private static long longNum(JsonNode m, String key) {
        return m.has(key) && m.get(key).has("N") ? Long.parseLong(m.get(key).get("N").asText("0")) : 0L;
    }

    private static double dbl(JsonNode m, String key) {
        String s = str(m, key);
        return s.isBlank() ? 0.0 : Double.parseDouble(s);
    }
}
