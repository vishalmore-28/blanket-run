package com.wemakedevs.blanketrun.service;

import com.wemakedevs.blanketrun.aws.NotificationService;
import com.wemakedevs.blanketrun.aws.ProofStorageService;
import com.wemakedevs.blanketrun.dto.AdminSummaryResponse;
import com.wemakedevs.blanketrun.dto.ClaimRequest;
import com.wemakedevs.blanketrun.dto.CreateBundleRequest;
import com.wemakedevs.blanketrun.dto.CreateShelterRequest;
import com.wemakedevs.blanketrun.dto.CreateVolunteerRequest;
import com.wemakedevs.blanketrun.dto.DashboardResponse;
import com.wemakedevs.blanketrun.dto.DispatchRecommendation;
import com.wemakedevs.blanketrun.dto.RaceSimulationResult;
import com.wemakedevs.blanketrun.dto.SplitClaimRequest;
import com.wemakedevs.blanketrun.dto.UpdateBundleRequest;
import com.wemakedevs.blanketrun.dto.UpdateShelterNeedsRequest;
import com.wemakedevs.blanketrun.dto.VolunteerLeaderboardEntry;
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
import com.wemakedevs.blanketrun.store.InventoryStore;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;

@Service
public class BlanketRunService {

    private final InventoryStore store;
    private final NotificationService notifications;
    private final ProofStorageService proofStorage;
    private final Environment environment;
    private final SeedDataInitializer seeder;
    private final AtomicInteger conflictsBlocked = new AtomicInteger(0);

    public BlanketRunService(
            InventoryStore store,
            NotificationService notifications,
            ProofStorageService proofStorage,
            Environment environment,
            SeedDataInitializer seeder
    ) {
        this.store = store;
        this.notifications = notifications;
        this.proofStorage = proofStorage;
        this.environment = environment;
        this.seeder = seeder;
    }

    public DashboardResponse getDashboard() {
        List<CollectionPoint> points = store.findAllCollectionPoints().stream()
                .sorted(Comparator.comparing(CollectionPoint::getId))
                .toList();
        List<DonationBundle> bundles = store.findAllBundles().stream()
                .sorted(Comparator.comparing(DonationBundle::getId))
                .toList();
        List<Shelter> shelters = store.findAllShelters().stream()
                .sorted(Comparator.comparing(Shelter::getUrgency).thenComparing(Shelter::getId))
                .toList();
        List<Volunteer> volunteers = store.findAllVolunteers().stream()
                .sorted(Comparator.comparing(Volunteer::getName))
                .toList();
        List<VolunteerClaim> claims = store.findAllClaims().stream()
                .sorted(Comparator.comparing(VolunteerClaim::getUpdatedAt).reversed())
                .toList();
        List<StockLedgerEntry> ledger = store.findAllLedgerEntries().stream()
                .sorted(Comparator.comparing(StockLedgerEntry::getTimestamp).reversed())
                .toList();

        List<DispatchRecommendation> recommendations = computeRecommendations(points, bundles, shelters);
        List<VolunteerLeaderboardEntry> leaderboard = computeLeaderboard(claims);

        int availableBundles = (int) bundles.stream()
                .filter(b -> b.getStatus() == BundleStatus.AVAILABLE)
                .count();
        int activeRuns = (int) claims.stream()
                .filter(c -> c.getStatus() == ClaimStatus.CLAIMED
                        || c.getStatus() == ClaimStatus.IN_TRANSIT
                        || c.getStatus() == ClaimStatus.REROUTE_SUGGESTED)
                .count();
        int deliveredRuns = (int) claims.stream()
                .filter(c -> c.getStatus() == ClaimStatus.DELIVERED)
                .count();
        int verifiedRuns = (int) claims.stream()
                .filter(c -> c.getStatus() == ClaimStatus.DELIVERED && c.isVerifiedByAdmin())
                .count();
        int rerouteAlerts = (int) claims.stream()
                .filter(c -> c.getStatus() == ClaimStatus.REROUTE_SUGGESTED)
                .count();
        int totalBlanketsAvailable = bundles.stream()
                .filter(b -> b.getStatus() == BundleStatus.AVAILABLE)
                .mapToInt(DonationBundle::getBlanketCount)
                .sum();
        int totalUnmetShelterBlankets = shelters.stream()
                .mapToInt(Shelter::getRemainingBlanketsNeeded)
                .sum();

        String activeProfile = environment.getActiveProfiles().length > 0
                ? String.join(",", environment.getActiveProfiles())
                : "local";

        return new DashboardResponse(
                points,
                bundles,
                shelters,
                volunteers,
                claims,
                notifications.recentAlerts(),
                recommendations,
                ledger,
                leaderboard,
                new DashboardResponse.Stats(
                        availableBundles,
                        activeRuns,
                        deliveredRuns,
                        verifiedRuns,
                        rerouteAlerts,
                        totalBlanketsAvailable,
                        totalUnmetShelterBlankets,
                        conflictsBlocked.get()
                ),
                new DashboardResponse.AwsModeInfo(
                        activeProfile,
                        store.storageBackendName(),
                        notifications.backendName(),
                        proofStorage.backendName(),
                        System.getProperty("java.vendor") + " " + System.getProperty("java.version")
                )
        );
    }

    public List<DonationBundle> listBundles(BundleStatus status, String zone, String query) {
        Map<String, CollectionPoint> pointMap = new LinkedHashMap<>();
        store.findAllCollectionPoints().forEach(p -> pointMap.put(p.getId(), p));
        String q = query == null ? "" : query.trim().toLowerCase();

        return store.findAllBundles().stream()
                .filter(b -> status == null || b.getStatus() == status)
                .filter(b -> {
                    if (zone == null || zone.isBlank() || "ALL".equalsIgnoreCase(zone)) return true;
                    CollectionPoint cp = pointMap.get(b.getCollectionPointId());
                    return cp != null && cp.getZone().equalsIgnoreCase(zone);
                })
                .filter(b -> {
                    if (q.isEmpty()) return true;
                    CollectionPoint cp = pointMap.get(b.getCollectionPointId());
                    return b.getTitle().toLowerCase().contains(q)
                            || (cp != null && cp.getName().toLowerCase().contains(q));
                })
                .sorted(Comparator.comparing(DonationBundle::getId))
                .toList();
    }

    public DonationBundle getBundle(String id) {
        return requireBundle(id);
    }

    public DonationBundle createBundle(CreateBundleRequest req) {
        CollectionPoint point = requireCollectionPoint(req.collectionPointId());
        if (req.blanketCount() + req.jacketCount() + req.thermalCount() <= 0) {
            throw new BadRequestException("Bundle must contain at least 1 winter item.");
        }

        String id = "bnd-" + UUID.randomUUID().toString().substring(0, 6);
        DonationBundle bundle = new DonationBundle(
                id,
                point.getId(),
                req.title().trim(),
                req.blanketCount(),
                req.jacketCount(),
                req.thermalCount(),
                BundleStatus.AVAILABLE,
                null,
                null,
                0L,
                Instant.now()
        );
        DonationBundle saved = store.saveBundle(bundle);
        recordLedger("BUNDLE_LOGGED", saved.getId(), null, point.getVolunteerLead(),
                saved.getBlanketCount(), saved.getJacketCount(), 0L,
                "Logged '" + saved.getTitle() + "' at " + point.getName());

        notifications.publishAlert(
                "BUNDLE_ADDED",
                "New bundle '" + saved.getTitle() + "' logged at " + point.getName()
                        + " (" + saved.getBlanketCount() + " blankets, " + saved.getJacketCount() + " jackets).",
                Map.of("bundleId", saved.getId(), "collectionPointId", point.getId())
        );
        return saved;
    }

    public DonationBundle updateBundle(String id, UpdateBundleRequest req) {
        DonationBundle bundle = requireBundle(id);
        if (bundle.getStatus() != BundleStatus.AVAILABLE) {
            throw new BadRequestException("Only AVAILABLE bundles can be edited.");
        }
        if (req.blanketCount() + req.jacketCount() + req.thermalCount() <= 0) {
            throw new BadRequestException("Bundle must contain at least 1 winter item.");
        }
        String hubId = bundle.getCollectionPointId();
        if (req.collectionPointId() != null && !req.collectionPointId().isBlank()) {
            hubId = requireCollectionPoint(req.collectionPointId()).getId();
        }
        int deltaB = req.blanketCount() - bundle.getBlanketCount();
        int deltaJ = req.jacketCount() - bundle.getJacketCount();

        bundle.setTitle(req.title().trim());
        bundle.setBlanketCount(req.blanketCount());
        bundle.setJacketCount(req.jacketCount());
        bundle.setThermalCount(req.thermalCount());
        bundle.setCollectionPointId(hubId);
        bundle.setUpdatedAt(Instant.now());
        DonationBundle saved = store.saveBundle(bundle);

        recordLedger("BUNDLE_UPDATED", saved.getId(), null, "Coordinator",
                deltaB, deltaJ, saved.getVersion(),
                "Updated bundle '" + saved.getTitle() + "' quantities");
        return saved;
    }

    public DonationBundle cancelBundle(String id) {
        DonationBundle bundle = requireBundle(id);
        if (bundle.getStatus() != BundleStatus.AVAILABLE) {
            throw new BadRequestException("Only AVAILABLE bundles can be cancelled. Release active claim first.");
        }
        DonationBundle cancelled = store.atomicTransitionBundle(
                bundle.getId(),
                bundle.getVersion(),
                BundleStatus.AVAILABLE,
                BundleStatus.CANCELLED,
                null,
                null
        );
        recordLedger("BUNDLE_CANCELLED", cancelled.getId(), null, "Coordinator",
                -cancelled.getBlanketCount(), -cancelled.getJacketCount(), cancelled.getVersion(),
                "Cancelled bundle '" + cancelled.getTitle() + "'");
        return cancelled;
    }

    public List<Shelter> listShelters(String zone, UrgencyLevel urgency, String query) {
        String q = query == null ? "" : query.trim().toLowerCase();
        return store.findAllShelters().stream()
                .filter(s -> zone == null || zone.isBlank() || "ALL".equalsIgnoreCase(zone) || s.getZone().equalsIgnoreCase(zone))
                .filter(s -> urgency == null || s.getUrgency() == urgency)
                .filter(s -> q.isEmpty() || s.getName().toLowerCase().contains(q) || s.getZone().toLowerCase().contains(q))
                .sorted(Comparator.comparing(Shelter::getUrgency).thenComparing(Shelter::getId))
                .toList();
    }

    public Shelter getShelter(String id) {
        return store.findShelterById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Shelter not found: " + id));
    }

    public Shelter createShelter(CreateShelterRequest req) {
        String id = "sh-" + UUID.randomUUID().toString().substring(0, 6);
        double lat = req.latitude() != null ? req.latitude() : 28.6350;
        double lon = req.longitude() != null ? req.longitude() : 77.2250;
        Shelter shelter = new Shelter(
                id,
                req.name().trim(),
                req.zone().trim(),
                req.contactPhone().trim(),
                req.blanketsNeeded(),
                req.jacketsNeeded(),
                0,
                0,
                req.urgency(),
                req.notes() == null ? "" : req.notes().trim(),
                lat,
                lon,
                Instant.now()
        );
        Shelter saved = store.saveShelter(shelter);
        recordLedger("SHELTER_CREATED", "-", saved.getId(), "Coordinator",
                saved.getBlanketsNeeded(), saved.getJacketsNeeded(), 0L,
                "Added shelter " + saved.getName() + " (" + saved.getUrgency() + ")");
        notifications.publishAlert(
                "SHELTER_CREATED",
                "New shelter registered: " + saved.getName() + " (" + saved.getBlanketsNeeded() + " blankets needed).",
                Map.of("shelterId", saved.getId(), "urgency", saved.getUrgency().name())
        );
        return saved;
    }

    public List<Volunteer> listVolunteers() {
        return store.findAllVolunteers().stream()
                .sorted(Comparator.comparing(Volunteer::getName))
                .toList();
    }

    public Volunteer getVolunteer(String id) {
        return store.findVolunteerById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Volunteer not found: " + id));
    }

    public Volunteer registerVolunteer(CreateVolunteerRequest req) {
        String normalizedName = req.name().trim();
        Optional<Volunteer> existing = store.findAllVolunteers().stream()
                .filter(v -> v.getName().equalsIgnoreCase(normalizedName))
                .findFirst();
        if (existing.isPresent()) {
            throw new BadRequestException("Volunteer '" + normalizedName + "' is already registered.");
        }
        Instant now = Instant.now();
        Volunteer vol = new Volunteer(
                "vol-" + UUID.randomUUID().toString().substring(0, 6),
                normalizedName,
                req.zone().trim(),
                req.vehicleType().trim(),
                VolunteerAvailability.AVAILABLE,
                now,
                now
        );
        Volunteer saved = store.saveVolunteer(vol);
        recordLedger("VOLUNTEER_REGISTERED", "-", "-", saved.getName(),
                0, 0, 0L, "Registered in " + saved.getZone() + " (" + saved.getVehicleType() + ")");
        return saved;
    }

    public Volunteer updateVolunteerAvailability(String id, VolunteerAvailability availability) {
        Volunteer vol = getVolunteer(id);
        vol.setAvailability(availability);
        vol.setUpdatedAt(Instant.now());
        return store.saveVolunteer(vol);
    }

    public List<VolunteerClaim> getVolunteerDeliveries(String id) {
        Volunteer vol = getVolunteer(id);
        return store.findAllClaims().stream()
                .filter(c -> c.getVolunteerName().equalsIgnoreCase(vol.getName()))
                .sorted(Comparator.comparing(VolunteerClaim::getUpdatedAt).reversed())
                .toList();
    }

    public List<VolunteerClaim> listClaims() {
        return store.findAllClaims().stream()
                .sorted(Comparator.comparing(VolunteerClaim::getUpdatedAt).reversed())
                .toList();
    }

    public VolunteerClaim getClaim(String id) {
        return requireClaim(id);
    }

    public VolunteerClaim claimBundle(ClaimRequest req) {
        Shelter shelter = getShelter(req.shelterId());
        String volunteerName = req.volunteerName().trim();

        DonationBundle updatedBundle;
        try {
            updatedBundle = store.atomicTransitionBundle(
                    req.bundleId(),
                    req.expectedVersion(),
                    BundleStatus.AVAILABLE,
                    BundleStatus.CLAIMED,
                    volunteerName,
                    shelter.getId()
            );
        } catch (ConcurrentClaimException ex) {
            conflictsBlocked.incrementAndGet();
            recordLedger("CONFLICT_BLOCKED", req.bundleId(), shelter.getId(), volunteerName,
                    0, 0, req.expectedVersion(),
                    "Blocked stale claim v" + req.expectedVersion() + " (current v" + ex.getCurrentVersion() + ")");
            throw ex;
        }

        Instant now = Instant.now();
        VolunteerClaim claim = new VolunteerClaim(
                "clm-" + UUID.randomUUID().toString().substring(0, 6),
                updatedBundle.getId(),
                updatedBundle.getCollectionPointId(),
                volunteerName,
                shelter.getId(),
                ClaimStatus.CLAIMED,
                updatedBundle.getBlanketCount(),
                updatedBundle.getJacketCount(),
                updatedBundle.getThermalCount(),
                null,
                null,
                null,
                null,
                now,
                now
        );
        VolunteerClaim savedClaim = store.saveClaim(claim);
        syncVolunteerAvailability(volunteerName, VolunteerAvailability.BUSY);

        recordLedger("BUNDLE_CLAIMED", updatedBundle.getId(), shelter.getId(), volunteerName,
                -updatedBundle.getBlanketCount(), -updatedBundle.getJacketCount(), updatedBundle.getVersion(),
                "Claimed full bundle for " + shelter.getName());

        notifications.publishAlert(
                "BUNDLE_CLAIMED",
                volunteerName + " claimed '" + updatedBundle.getTitle()
                        + "' for " + shelter.getName() + " (lock v" + updatedBundle.getVersion() + ").",
                Map.of("claimId", savedClaim.getId(), "bundleId", updatedBundle.getId(), "shelterId", shelter.getId())
        );
        return savedClaim;
    }

    public VolunteerClaim splitClaim(SplitClaimRequest req) {
        if (req.claimBlankets() + req.claimJackets() <= 0) {
            throw new BadRequestException("Split claim must request at least 1 blanket or jacket.");
        }
        Shelter shelter = getShelter(req.shelterId());
        DonationBundle existing = requireBundle(req.bundleId());
        String volunteerName = req.volunteerName().trim();

        if (req.claimBlankets() == existing.getBlanketCount() && req.claimJackets() == existing.getJacketCount()) {
            return claimBundle(new ClaimRequest(req.bundleId(), req.shelterId(), volunteerName, req.expectedVersion()));
        }

        DonationBundle parentAfterSplit;
        try {
            parentAfterSplit = store.atomicSplitDecrement(
                    req.bundleId(),
                    req.expectedVersion(),
                    req.claimBlankets(),
                    req.claimJackets()
            );
        } catch (ConcurrentClaimException ex) {
            conflictsBlocked.incrementAndGet();
            recordLedger("CONFLICT_BLOCKED", req.bundleId(), shelter.getId(), volunteerName,
                    0, 0, req.expectedVersion(),
                    "Blocked stale split claim v" + req.expectedVersion());
            throw ex;
        }

        Instant now = Instant.now();
        String splitBundleId = "bnd-sp-" + UUID.randomUUID().toString().substring(0, 5);
        DonationBundle splitBundle = store.saveBundle(new DonationBundle(
                splitBundleId,
                parentAfterSplit.getCollectionPointId(),
                parentAfterSplit.getTitle() + " (Split)",
                req.claimBlankets(),
                req.claimJackets(),
                0,
                BundleStatus.CLAIMED,
                volunteerName,
                shelter.getId(),
                1L,
                now
        ));

        VolunteerClaim claim = store.saveClaim(new VolunteerClaim(
                "clm-" + UUID.randomUUID().toString().substring(0, 6),
                splitBundle.getId(),
                splitBundle.getCollectionPointId(),
                volunteerName,
                shelter.getId(),
                ClaimStatus.CLAIMED,
                req.claimBlankets(),
                req.claimJackets(),
                0,
                null,
                null,
                null,
                null,
                now,
                now
        ));
        syncVolunteerAvailability(volunteerName, VolunteerAvailability.BUSY);

        recordLedger("SPLIT_CLAIMED", existing.getId(), shelter.getId(), volunteerName,
                -req.claimBlankets(), -req.claimJackets(), parentAfterSplit.getVersion(),
                "Split " + req.claimBlankets() + "B/" + req.claimJackets() + "J into " + splitBundleId);

        notifications.publishAlert(
                "SPLIT_CLAIMED",
                volunteerName + " split-claimed " + req.claimBlankets() + " blankets & "
                        + req.claimJackets() + " jackets from '" + existing.getTitle() + "' for " + shelter.getName() + ".",
                Map.of("claimId", claim.getId(), "parentBundleId", existing.getId(), "splitBundleId", splitBundleId)
        );
        return claim;
    }

    public VolunteerClaim autoDispatchBestMatch(String volunteerName) {
        String actor = (volunteerName == null || volunteerName.isBlank()) ? "Vishal More" : volunteerName.trim();
        DashboardResponse dash = getDashboard();
        DispatchRecommendation top = dash.recommendations().stream()
                .findFirst()
                .orElseThrow(() -> new BadRequestException("No available bundles or unmet shelter needs to auto-match."));

        DonationBundle bundle = requireBundle(top.bundleId());
        return claimBundle(new ClaimRequest(bundle.getId(), top.shelterId(), actor, bundle.getVersion()));
    }

    public VolunteerClaim startTransit(String claimId) {
        VolunteerClaim claim = requireClaim(claimId);
        if (claim.getStatus() != ClaimStatus.CLAIMED && claim.getStatus() != ClaimStatus.REROUTE_SUGGESTED) {
            throw new BadRequestException("Only CLAIMED runs can start transit. Current status: " + claim.getStatus());
        }
        DonationBundle bundle = requireBundle(claim.getBundleId());
        if (bundle.getStatus() == BundleStatus.CLAIMED) {
            bundle = store.atomicTransitionBundle(
                    bundle.getId(),
                    bundle.getVersion(),
                    BundleStatus.CLAIMED,
                    BundleStatus.IN_TRANSIT,
                    claim.getVolunteerName(),
                    claim.getShelterId()
            );
        }
        claim.setStatus(ClaimStatus.IN_TRANSIT);
        claim.setUpdatedAt(Instant.now());
        VolunteerClaim saved = store.saveClaim(claim);
        recordLedger("PICKUP_IN_TRANSIT", bundle.getId(), claim.getShelterId(), claim.getVolunteerName(),
                0, 0, bundle.getVersion(), "Volunteer picked up bundle and started route");

        notifications.publishAlert(
                "PICKUP_IN_TRANSIT",
                claim.getVolunteerName() + " picked up bundle '" + bundle.getTitle() + "' and is en route.",
                Map.of("claimId", claimId, "bundleId", bundle.getId())
        );
        return saved;
    }

    public Shelter updateShelterNeeds(String shelterId, UpdateShelterNeedsRequest req) {
        Shelter shelter = getShelter(shelterId);
        shelter.setBlanketsNeeded(req.blanketsNeeded());
        shelter.setJacketsNeeded(req.jacketsNeeded());
        shelter.setUrgency(req.urgency());
        if (req.notes() != null) {
            shelter.setNotes(req.notes().trim());
        }
        shelter.setUpdatedAt(Instant.now());
        Shelter saved = store.saveShelter(shelter);

        reconcileActiveClaimsForShelterChange(saved);
        notifications.publishAlert(
                "SHELTER_UPDATED",
                saved.getName() + " updated requirement to " + saved.getBlanketsNeeded()
                        + " blankets / " + saved.getJacketsNeeded() + " jackets (" + saved.getUrgency() + ").",
                Map.of("shelterId", saved.getId())
        );
        return saved;
    }

    public VolunteerClaim rerouteClaim(String claimId, String newShelterId) {
        VolunteerClaim claim = requireClaim(claimId);
        if (claim.getStatus() == ClaimStatus.DELIVERED || claim.getStatus() == ClaimStatus.RELEASED) {
            throw new BadRequestException("Cannot reroute a completed or released claim.");
        }
        Shelter newShelter = getShelter(newShelterId);

        DonationBundle bundle = requireBundle(claim.getBundleId());
        DonationBundle updated = store.atomicTransitionBundle(
                bundle.getId(),
                bundle.getVersion(),
                bundle.getStatus(),
                bundle.getStatus(),
                claim.getVolunteerName(),
                newShelter.getId()
        );

        claim.setShelterId(newShelter.getId());
        claim.setStatus(updated.getStatus() == BundleStatus.IN_TRANSIT ? ClaimStatus.IN_TRANSIT : ClaimStatus.CLAIMED);
        claim.setAlertReason(null);
        claim.setSuggestedShelterId(null);
        claim.setSuggestedShelterName(null);
        claim.setUpdatedAt(Instant.now());
        VolunteerClaim saved = store.saveClaim(claim);
        recordLedger("ROUTE_REROUTED", bundle.getId(), newShelter.getId(), claim.getVolunteerName(),
                0, 0, updated.getVersion(), "Mid-route reroute accepted to " + newShelter.getName());

        notifications.publishAlert(
                "ROUTE_REROUTED",
                claim.getVolunteerName() + " rerouted bundle '" + bundle.getTitle() + "' to " + newShelter.getName() + ".",
                Map.of("claimId", claimId, "newShelterId", newShelter.getId())
        );
        return saved;
    }

    public VolunteerClaim completeDelivery(String claimId, MultipartFile proofFile) {
        VolunteerClaim claim = requireClaim(claimId);
        if (claim.getStatus() == ClaimStatus.DELIVERED || claim.getStatus() == ClaimStatus.RELEASED) {
            throw new BadRequestException("Claim is already " + claim.getStatus());
        }
        if (claim.getStatus() == ClaimStatus.CLAIMED) {
            throw new BadRequestException("Move delivery to IN_TRANSIT before marking DELIVERED.");
        }
        if (proofFile == null || proofFile.isEmpty()) {
            throw new BadRequestException("Delivery proof photo or PDF is required to complete delivery.");
        }

        byte[] proofBytes;
        try {
            proofBytes = proofFile.getBytes();
        } catch (IOException e) {
            throw new BadRequestException("Failed to read uploaded proof file.");
        }
        String proofKey = proofStorage.storeProof(
                claimId,
                proofFile.getOriginalFilename(),
                proofFile.getContentType(),
                proofBytes
        );

        DonationBundle bundle = requireBundle(claim.getBundleId());
        DonationBundle deliveredBundle = store.atomicTransitionBundle(
                bundle.getId(),
                bundle.getVersion(),
                bundle.getStatus(),
                BundleStatus.DELIVERED,
                claim.getVolunteerName(),
                claim.getShelterId()
        );

        Shelter shelter = getShelter(claim.getShelterId());
        shelter.setBlanketsFulfilled(shelter.getBlanketsFulfilled() + claim.getBlanketsCount());
        shelter.setJacketsFulfilled(shelter.getJacketsFulfilled() + claim.getJacketsCount());
        if (shelter.getRemainingBlanketsNeeded() == 0 && shelter.getRemainingJacketsNeeded() == 0) {
            shelter.setUrgency(UrgencyLevel.NORMAL);
        }
        shelter.setUpdatedAt(Instant.now());
        store.saveShelter(shelter);

        claim.setStatus(ClaimStatus.DELIVERED);
        claim.setAlertReason(null);
        claim.setSuggestedShelterId(null);
        claim.setSuggestedShelterName(null);
        claim.setProofKey(proofKey);
        claim.setProofFilename(proofFile.getOriginalFilename());
        claim.setProofContentType(proofFile.getContentType());
        claim.setProofSizeBytes(proofBytes.length);
        claim.setUpdatedAt(Instant.now());
        VolunteerClaim saved = store.saveClaim(claim);
        syncVolunteerAvailability(claim.getVolunteerName(), VolunteerAvailability.AVAILABLE);

        recordLedger("DELIVERED", bundle.getId(), shelter.getId(), claim.getVolunteerName(),
                claim.getBlanketsCount(), claim.getJacketsCount(), deliveredBundle.getVersion(),
                "Delivered to " + shelter.getName() + " with proof " + proofKey);

        notifications.publishAlert(
                "DELIVERY_COMPLETED",
                claim.getVolunteerName() + " delivered " + claim.getBlanketsCount() + " blankets & "
                        + claim.getJacketsCount() + " jackets to " + shelter.getName() + ".",
                Map.of("claimId", claimId, "shelterId", shelter.getId(), "proofKey", proofKey)
        );
        return saved;
    }

    public VolunteerClaim verifyDelivery(String claimId, String adminName) {
        VolunteerClaim claim = requireClaim(claimId);
        if (claim.getStatus() != ClaimStatus.DELIVERED) {
            throw new BadRequestException("Only DELIVERED runs can be verified by an administrator.");
        }
        if (claim.getProofKey() == null || claim.getProofKey().isBlank()) {
            throw new BadRequestException("Delivery cannot be verified without uploaded proof.");
        }
        String verifier = (adminName == null || adminName.isBlank()) ? "Admin Coordinator" : adminName.trim();
        claim.setVerifiedByAdmin(true);
        claim.setVerifiedBy(verifier);
        claim.setVerifiedAt(Instant.now());
        claim.setUpdatedAt(Instant.now());
        VolunteerClaim saved = store.saveClaim(claim);

        recordLedger("DELIVERY_VERIFIED", claim.getBundleId(), claim.getShelterId(), verifier,
                0, 0, 0L, "Admin verified proof " + claim.getProofKey() + " for " + claim.getId());
        notifications.publishAlert(
                "DELIVERY_VERIFIED",
                "Admin verified delivery " + claim.getId() + " (" + claim.getVolunteerName() + ").",
                Map.of("claimId", claim.getId(), "verifiedBy", verifier)
        );
        return saved;
    }

    public VolunteerClaim releaseClaim(String claimId) {
        VolunteerClaim claim = requireClaim(claimId);
        if (claim.getStatus() == ClaimStatus.DELIVERED || claim.getStatus() == ClaimStatus.RELEASED) {
            throw new BadRequestException("Cannot release claim with status " + claim.getStatus());
        }

        DonationBundle bundle = requireBundle(claim.getBundleId());
        DonationBundle restored = store.atomicTransitionBundle(
                bundle.getId(),
                bundle.getVersion(),
                bundle.getStatus(),
                BundleStatus.AVAILABLE,
                null,
                null
        );

        claim.setStatus(ClaimStatus.RELEASED);
        claim.setAlertReason(null);
        claim.setSuggestedShelterId(null);
        claim.setSuggestedShelterName(null);
        claim.setUpdatedAt(Instant.now());
        VolunteerClaim saved = store.saveClaim(claim);
        syncVolunteerAvailability(claim.getVolunteerName(), VolunteerAvailability.AVAILABLE);

        recordLedger("CLAIM_RELEASED", bundle.getId(), claim.getShelterId(), claim.getVolunteerName(),
                claim.getBlanketsCount(), claim.getJacketsCount(), restored.getVersion(),
                "Released claim back to AVAILABLE stock");

        notifications.publishAlert(
                "CLAIM_RELEASED",
                claim.getVolunteerName() + " released '" + bundle.getTitle() + "' back to available stock.",
                Map.of("claimId", claimId, "bundleId", bundle.getId())
        );
        return saved;
    }

    public RaceSimulationResult simulateRaceCondition(String bundleId, String shelterId) {
        DonationBundle bundle = requireBundle(bundleId);
        if (bundle.getStatus() != BundleStatus.AVAILABLE) {
            throw new BadRequestException("Pick an AVAILABLE bundle to simulate concurrent claims.");
        }
        getShelter(shelterId);

        long snapshotVersion = bundle.getVersion();
        List<String> volunteers = List.of(
                "Aarav (Volunteer 1)",
                "Diya (Volunteer 2)",
                "Kabir (Volunteer 3)",
                "Meera (Volunteer 4)",
                "Rohan (Volunteer 5)"
        );

        ExecutorService pool = Executors.newFixedThreadPool(volunteers.size());
        CountDownLatch ready = new CountDownLatch(volunteers.size());
        CountDownLatch startGate = new CountDownLatch(1);
        List<Callable<RaceSimulationResult.AttemptOutcome>> tasks = new ArrayList<>();

        for (String vol : volunteers) {
            tasks.add(() -> {
                ready.countDown();
                startGate.await();
                try {
                    VolunteerClaim claim = claimBundle(new ClaimRequest(bundleId, shelterId, vol, snapshotVersion));
                    return new RaceSimulationResult.AttemptOutcome(
                            vol,
                            201,
                            "Claimed successfully (" + claim.getId() + ", lock v" + (snapshotVersion + 1) + ")"
                    );
                } catch (ConcurrentClaimException ex) {
                    return new RaceSimulationResult.AttemptOutcome(
                            vol,
                            409,
                            "Rejected safely (stale v" + snapshotVersion + ", current v" + ex.getCurrentVersion() + ")"
                    );
                }
            });
        }

        try {
            List<Future<RaceSimulationResult.AttemptOutcome>> futures = new ArrayList<>();
            for (var t : tasks) {
                futures.add(pool.submit(t));
            }
            ready.await();
            startGate.countDown();

            List<RaceSimulationResult.AttemptOutcome> outcomes = new ArrayList<>();
            for (var f : futures) {
                outcomes.add(f.get());
            }

            int wins = (int) outcomes.stream().filter(o -> o.httpStatus() == 201).count();
            int conflicts = (int) outcomes.stream().filter(o -> o.httpStatus() == 409).count();
            String winner = outcomes.stream()
                    .filter(o -> o.httpStatus() == 201)
                    .map(RaceSimulationResult.AttemptOutcome::volunteerName)
                    .findFirst()
                    .orElse("None");
            DonationBundle finalBundle = requireBundle(bundleId);
            boolean passed = wins == 1 && conflicts == volunteers.size() - 1
                    && finalBundle.getStatus() == BundleStatus.CLAIMED;

            return new RaceSimulationResult(
                    bundleId,
                    winner,
                    finalBundle.getStatus().name(),
                    volunteers.size(),
                    wins,
                    conflicts,
                    passed,
                    "All 5 threads read version v" + snapshotVersion
                            + " and fired concurrently. Only the first atomic conditional update (version="
                            + snapshotVersion + " AND status=AVAILABLE) incremented the lock to v"
                            + finalBundle.getVersion() + "; the remaining 4 failed safely with HTTP 409 Conflict.",
                    outcomes
            );
        } catch (Exception e) {
            throw new IllegalStateException("Race simulation interrupted", e);
        } finally {
            pool.shutdownNow();
        }
    }

    public AdminSummaryResponse getAdminSummary() {
        DashboardResponse dash = getDashboard();
        List<DonationBundle> bundles = dash.bundles();
        List<Shelter> shelters = dash.shelters();
        List<VolunteerClaim> claims = dash.claims();
        List<Volunteer> volunteers = dash.volunteers();

        Map<String, String> pointZone = new LinkedHashMap<>();
        dash.collectionPoints().forEach(p -> pointZone.put(p.getId(), p.getZone()));

        Map<String, Integer> availableByZone = new LinkedHashMap<>();
        for (DonationBundle b : bundles) {
            if (b.getStatus() == BundleStatus.AVAILABLE) {
                String z = pointZone.getOrDefault(b.getCollectionPointId(), "Other");
                availableByZone.merge(z, b.getBlanketCount(), Integer::sum);
            }
        }

        int reservedOrClaimed = (int) bundles.stream()
                .filter(b -> b.getStatus() == BundleStatus.CLAIMED || b.getStatus() == BundleStatus.RESERVED)
                .count();
        int inTransit = (int) claims.stream()
                .filter(c -> c.getStatus() == ClaimStatus.IN_TRANSIT || c.getStatus() == ClaimStatus.REROUTE_SUGGESTED)
                .count();
        int cancelled = (int) bundles.stream().filter(b -> b.getStatus() == BundleStatus.CANCELLED).count();
        int totalBlanketsDonated = bundles.stream()
                .filter(b -> b.getStatus() != BundleStatus.CANCELLED)
                .mapToInt(DonationBundle::getBlanketCount)
                .sum();
        int totalBlanketsDelivered = claims.stream()
                .filter(c -> c.getStatus() == ClaimStatus.DELIVERED)
                .mapToInt(VolunteerClaim::getBlanketsCount)
                .sum();
        int urgentShelters = (int) shelters.stream()
                .filter(s -> s.getUrgency() == UrgencyLevel.CRITICAL && s.getRemainingBlanketsNeeded() > 0)
                .count();
        int availableVols = (int) volunteers.stream()
                .filter(v -> v.getAvailability() == VolunteerAvailability.AVAILABLE)
                .count();

        return new AdminSummaryResponse(
                bundles.size(),
                dash.stats().availableBundles(),
                reservedOrClaimed,
                inTransit,
                dash.stats().deliveredRuns(),
                dash.stats().verifiedRuns(),
                cancelled,
                totalBlanketsDonated,
                totalBlanketsDelivered,
                dash.stats().totalUnmetShelterBlankets(),
                urgentShelters,
                volunteers.size(),
                availableVols,
                dash.stats().conflictsBlocked(),
                availableByZone,
                dash.leaderboard(),
                dash.alerts(),
                dash.ledger()
        );
    }

    public List<StockLedgerEntry> listAuditLog() {
        return store.findAllLedgerEntries().stream()
                .sorted(Comparator.comparing(StockLedgerEntry::getTimestamp).reversed())
                .toList();
    }

    public String exportAuditCsv() {
        StringBuilder sb = new StringBuilder();
        sb.append("id,timestamp,action,bundleId,shelterId,actor,blanketsDelta,jacketsDelta,lockVersion,detail\n");
        listAuditLog().forEach(e -> sb.append(csvCell(e.getId())).append(',')
                .append(csvCell(e.getTimestamp().toString())).append(',')
                .append(csvCell(e.getAction())).append(',')
                .append(csvCell(e.getBundleId())).append(',')
                .append(csvCell(e.getShelterId())).append(',')
                .append(csvCell(e.getActor())).append(',')
                .append(e.getBlanketsDelta()).append(',')
                .append(e.getJacketsDelta()).append(',')
                .append(e.getLockVersion()).append(',')
                .append(csvCell(e.getDetail())).append('\n'));
        return sb.toString();
    }

    public DashboardResponse resetDemoData() {
        store.clearAllForReset();
        conflictsBlocked.set(0);
        seeder.seed();
        return getDashboard();
    }

    public Optional<ProofStorageService.StoredProof> getProof(String key) {
        return proofStorage.loadProof(key);
    }

    public List<DispatchRecommendation> computeRecommendations(
            List<CollectionPoint> points,
            List<DonationBundle> bundles,
            List<Shelter> shelters
    ) {
        Map<String, CollectionPoint> pointMap = new LinkedHashMap<>();
        points.forEach(p -> pointMap.put(p.getId(), p));

        List<DispatchRecommendation> recs = new ArrayList<>();
        for (DonationBundle b : bundles) {
            if (b.getStatus() != BundleStatus.AVAILABLE || b.getTotalItems() <= 0) {
                continue;
            }
            CollectionPoint cp = pointMap.get(b.getCollectionPointId());
            if (cp == null) continue;

            for (Shelter s : shelters) {
                int remB = s.getRemainingBlanketsNeeded();
                int remJ = s.getRemainingJacketsNeeded();
                if (remB <= 0 && remJ <= 0) continue;

                double distKm = haversineKm(cp.getLatitude(), cp.getLongitude(), s.getLatitude(), s.getLongitude());
                int etaMin = Math.max(8, (int) Math.round(distKm * 3.8 + 5));

                int urgencyScore = switch (s.getUrgency()) {
                    case CRITICAL -> 45;
                    case HIGH -> 30;
                    case NORMAL -> 15;
                };
                int usefulBlankets = Math.min(b.getBlanketCount(), remB);
                int usefulJackets = Math.min(b.getJacketCount(), remJ);
                double utilization = (double) (usefulBlankets + usefulJackets)
                        / Math.max(1, b.getBlanketCount() + b.getJacketCount());
                int fitScore = (int) Math.round(utilization * 35);
                int proximityScore = Math.max(0, (int) Math.round(20 - distKm * 1.4));
                int matchScore = Math.min(99, urgencyScore + fitScore + proximityScore);

                String reason = String.format(
                        "%s priority · %.1f km (%d min) · Covers %d/%d blankets needed",
                        s.getUrgency(), distKm, etaMin, usefulBlankets, remB
                );

                recs.add(new DispatchRecommendation(
                        b.getId(),
                        b.getTitle(),
                        cp.getId(),
                        cp.getName(),
                        s.getId(),
                        s.getName(),
                        s.getUrgency().name(),
                        b.getBlanketCount(),
                        b.getJacketCount(),
                        remB,
                        Math.round(distKm * 10.0) / 10.0,
                        etaMin,
                        matchScore,
                        reason
                ));
            }
        }

        return recs.stream()
                .sorted(Comparator.comparingInt(DispatchRecommendation::matchScore).reversed())
                .limit(5)
                .toList();
    }

    private List<VolunteerLeaderboardEntry> computeLeaderboard(List<VolunteerClaim> claims) {
        Map<String, List<VolunteerClaim>> byVol = new LinkedHashMap<>();
        for (VolunteerClaim c : claims) {
            if (c.getStatus() == ClaimStatus.RELEASED) continue;
            byVol.computeIfAbsent(c.getVolunteerName(), k -> new ArrayList<>()).add(c);
        }

        List<VolunteerLeaderboardEntry> list = new ArrayList<>();
        for (var entry : byVol.entrySet()) {
            String name = entry.getKey();
            List<VolunteerClaim> vClaims = entry.getValue();
            int delivered = (int) vClaims.stream().filter(c -> c.getStatus() == ClaimStatus.DELIVERED).count();
            int active = vClaims.size() - delivered;
            int blankets = vClaims.stream().mapToInt(VolunteerClaim::getBlanketsCount).sum();
            int jackets = vClaims.stream().mapToInt(VolunteerClaim::getJacketsCount).sum();
            String badge = delivered >= 2 ? "Winter Hero"
                    : (delivered == 1 ? "Verified Courier" : "Active Responder");
            list.add(new VolunteerLeaderboardEntry(name, vClaims.size(), delivered, active, blankets, jackets, badge));
        }

        return list.stream()
                .sorted(Comparator
                        .comparingInt(VolunteerLeaderboardEntry::deliveredRuns).reversed()
                        .thenComparingInt(VolunteerLeaderboardEntry::blanketsMoved).reversed())
                .toList();
    }

    private void reconcileActiveClaimsForShelterChange(Shelter updatedShelter) {
        List<Shelter> allShelters = store.findAllShelters();
        List<VolunteerClaim> activeClaims = store.findAllClaims().stream()
                .filter(c -> c.getStatus() == ClaimStatus.CLAIMED
                        || c.getStatus() == ClaimStatus.IN_TRANSIT
                        || c.getStatus() == ClaimStatus.REROUTE_SUGGESTED)
                .toList();

        int remainingBlankets = updatedShelter.getRemainingBlanketsNeeded();

        for (VolunteerClaim claim : activeClaims) {
            if (claim.getShelterId().equals(updatedShelter.getId()) && remainingBlankets < claim.getBlanketsCount()) {
                Optional<Shelter> alt = findBestAlternativeShelter(allShelters, updatedShelter.getId(), claim);
                claim.setStatus(ClaimStatus.REROUTE_SUGGESTED);
                claim.setAlertReason(updatedShelter.getName() + " now needs only "
                        + remainingBlankets + " more blankets (your load has " + claim.getBlanketsCount() + ").");
                alt.ifPresent(s -> {
                    claim.setSuggestedShelterId(s.getId());
                    claim.setSuggestedShelterName(s.getName());
                });
                claim.setUpdatedAt(Instant.now());
                store.saveClaim(claim);

                notifications.publishAlert(
                        "MID_ROUTE_REROUTE_ALERT",
                        "Mid-route change at " + updatedShelter.getName() + ": " + claim.getVolunteerName()
                                + " alerted to reroute" + alt.map(s -> " to " + s.getName()).orElse("") + ".",
                        Map.of("claimId", claim.getId(), "shelterId", updatedShelter.getId())
                );
            } else if (!claim.getShelterId().equals(updatedShelter.getId())
                    && updatedShelter.getUrgency() == UrgencyLevel.CRITICAL
                    && remainingBlankets > 0) {
                Shelter currentTarget = allShelters.stream()
                        .filter(s -> s.getId().equals(claim.getShelterId()))
                        .findFirst()
                        .orElse(null);
                if (currentTarget != null && currentTarget.getUrgency() == UrgencyLevel.NORMAL) {
                    claim.setStatus(ClaimStatus.REROUTE_SUGGESTED);
                    claim.setAlertReason(updatedShelter.getName() + " escalated to CRITICAL ("
                            + remainingBlankets + " blankets needed).");
                    claim.setSuggestedShelterId(updatedShelter.getId());
                    claim.setSuggestedShelterName(updatedShelter.getName());
                    claim.setUpdatedAt(Instant.now());
                    store.saveClaim(claim);

                    notifications.publishAlert(
                            "CRITICAL_SURGE_ALERT",
                            updatedShelter.getName() + " escalated to CRITICAL! Suggested reroute for "
                                    + claim.getVolunteerName() + ".",
                            Map.of("claimId", claim.getId(), "suggestedShelterId", updatedShelter.getId())
                    );
                }
            }
        }
    }

    private Optional<Shelter> findBestAlternativeShelter(List<Shelter> shelters, String excludeId, VolunteerClaim claim) {
        return shelters.stream()
                .filter(s -> !s.getId().equals(excludeId))
                .filter(s -> s.getRemainingBlanketsNeeded() > 0 || s.getRemainingJacketsNeeded() > 0)
                .sorted(Comparator
                        .comparing(Shelter::getUrgency)
                        .thenComparingInt(s -> -Math.min(claim.getBlanketsCount(), s.getRemainingBlanketsNeeded()))
                        .thenComparingInt(s -> -s.getRemainingBlanketsNeeded()))
                .findFirst();
    }

    private void syncVolunteerAvailability(String volunteerName, VolunteerAvailability availability) {
        store.findAllVolunteers().stream()
                .filter(v -> v.getName().equalsIgnoreCase(volunteerName))
                .findFirst()
                .ifPresent(v -> {
                    v.setAvailability(availability);
                    v.setUpdatedAt(Instant.now());
                    store.saveVolunteer(v);
                });
    }

    private void recordLedger(
            String action,
            String bundleId,
            String shelterId,
            String actor,
            int blanketsDelta,
            int jacketsDelta,
            long lockVersion,
            String detail
    ) {
        store.saveLedgerEntry(new StockLedgerEntry(
                "ldg-" + UUID.randomUUID().toString().substring(0, 6),
                action,
                bundleId,
                shelterId,
                actor,
                blanketsDelta,
                jacketsDelta,
                lockVersion,
                detail,
                Instant.now()
        ));
    }

    private static double haversineKm(double lat1, double lon1, double lat2, double lon2) {
        double r = 6371.0;
        double dLat = Math.toRadians(lat2 - lat1);
        double dLon = Math.toRadians(lon2 - lon1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                * Math.sin(dLon / 2) * Math.sin(dLon / 2);
        return 2 * r * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
    }

    private static String csvCell(String val) {
        if (val == null) return "";
        return "\"" + val.replace("\"", "\"\"") + "\"";
    }

    private CollectionPoint requireCollectionPoint(String id) {
        return store.findAllCollectionPoints().stream()
                .filter(p -> p.getId().equals(id))
                .findFirst()
                .orElseThrow(() -> new ResourceNotFoundException("Collection point not found: " + id));
    }

    private VolunteerClaim requireClaim(String claimId) {
        return store.findClaimById(claimId)
                .orElseThrow(() -> new ResourceNotFoundException("Claim not found: " + claimId));
    }

    private DonationBundle requireBundle(String bundleId) {
        return store.findBundleById(bundleId)
                .orElseThrow(() -> new ResourceNotFoundException("Bundle not found: " + bundleId));
    }
}
