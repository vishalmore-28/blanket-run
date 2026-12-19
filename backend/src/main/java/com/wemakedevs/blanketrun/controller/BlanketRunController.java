package com.wemakedevs.blanketrun.controller;

import com.wemakedevs.blanketrun.aws.ProofStorageService;
import com.wemakedevs.blanketrun.dto.AdminSummaryResponse;
import com.wemakedevs.blanketrun.dto.ClaimRequest;
import com.wemakedevs.blanketrun.dto.CreateBundleRequest;
import com.wemakedevs.blanketrun.dto.CreateShelterRequest;
import com.wemakedevs.blanketrun.dto.CreateVolunteerRequest;
import com.wemakedevs.blanketrun.dto.DashboardResponse;
import com.wemakedevs.blanketrun.dto.RaceSimulationResult;
import com.wemakedevs.blanketrun.dto.RerouteRequest;
import com.wemakedevs.blanketrun.dto.SplitClaimRequest;
import com.wemakedevs.blanketrun.dto.UpdateBundleRequest;
import com.wemakedevs.blanketrun.dto.UpdateShelterNeedsRequest;
import com.wemakedevs.blanketrun.dto.UpdateVolunteerAvailabilityRequest;
import com.wemakedevs.blanketrun.exception.ResourceNotFoundException;
import com.wemakedevs.blanketrun.model.BundleStatus;
import com.wemakedevs.blanketrun.model.DonationBundle;
import com.wemakedevs.blanketrun.model.Shelter;
import com.wemakedevs.blanketrun.model.StockLedgerEntry;
import com.wemakedevs.blanketrun.model.UrgencyLevel;
import com.wemakedevs.blanketrun.model.Volunteer;
import com.wemakedevs.blanketrun.model.VolunteerClaim;
import com.wemakedevs.blanketrun.service.BlanketRunService;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.nio.charset.StandardCharsets;
import java.util.List;

@RestController
@RequestMapping("/api")
@CrossOrigin(origins = "${app.cors.allowed-origins}")
public class BlanketRunController {

    private final BlanketRunService service;

    public BlanketRunController(BlanketRunService service) {
        this.service = service;
    }

    @GetMapping("/health")
    public ResponseEntity<?> health() {
        return ResponseEntity.ok(service.getDashboard().awsInfo());
    }

    @GetMapping("/dashboard")
    public DashboardResponse dashboard() {
        return service.getDashboard();
    }

    @GetMapping("/bundles")
    public List<DonationBundle> listBundles(
            @RequestParam(required = false) BundleStatus status,
            @RequestParam(required = false) String zone,
            @RequestParam(required = false) String q
    ) {
        return service.listBundles(status, zone, q);
    }

    @GetMapping("/bundles/{bundleId}")
    public DonationBundle getBundle(@PathVariable String bundleId) {
        return service.getBundle(bundleId);
    }

    @PostMapping("/bundles")
    public ResponseEntity<DonationBundle> createBundle(@Valid @RequestBody CreateBundleRequest req) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.createBundle(req));
    }

    @PutMapping("/bundles/{bundleId}")
    public DonationBundle updateBundle(
            @PathVariable String bundleId,
            @Valid @RequestBody UpdateBundleRequest req
    ) {
        return service.updateBundle(bundleId, req);
    }

    @DeleteMapping("/bundles/{bundleId}")
    public DonationBundle cancelBundle(@PathVariable String bundleId) {
        return service.cancelBundle(bundleId);
    }

    @GetMapping("/claims")
    public List<VolunteerClaim> listClaims() {
        return service.listClaims();
    }

    @GetMapping("/claims/{claimId}")
    public VolunteerClaim getClaim(@PathVariable String claimId) {
        return service.getClaim(claimId);
    }

    @PostMapping("/claims")
    public ResponseEntity<VolunteerClaim> claimBundle(@Valid @RequestBody ClaimRequest req) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.claimBundle(req));
    }

    @PostMapping("/claims/split")
    public ResponseEntity<VolunteerClaim> splitClaim(@Valid @RequestBody SplitClaimRequest req) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.splitClaim(req));
    }

    @PostMapping("/dispatch/auto-match")
    public ResponseEntity<VolunteerClaim> autoMatch(
            @RequestParam(defaultValue = "Vishal More") String volunteerName
    ) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.autoDispatchBestMatch(volunteerName));
    }

    @PostMapping("/claims/{claimId}/transit")
    public VolunteerClaim startTransit(@PathVariable String claimId) {
        return service.startTransit(claimId);
    }

    @PostMapping("/claims/{claimId}/reroute")
    public VolunteerClaim rerouteClaim(
            @PathVariable String claimId,
            @Valid @RequestBody RerouteRequest req
    ) {
        return service.rerouteClaim(claimId, req.newShelterId());
    }

    @PostMapping(value = "/claims/{claimId}/deliver", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public VolunteerClaim deliverWithProof(
            @PathVariable String claimId,
            @RequestPart(value = "file", required = false) MultipartFile file
    ) {
        return service.completeDelivery(claimId, file);
    }

    @PostMapping("/claims/{claimId}/verify")
    public VolunteerClaim verifyDelivery(
            @PathVariable String claimId,
            @RequestParam(defaultValue = "Admin Coordinator") String verifiedBy
    ) {
        return service.verifyDelivery(claimId, verifiedBy);
    }

    @PostMapping("/claims/{claimId}/release")
    public VolunteerClaim releaseClaim(@PathVariable String claimId) {
        return service.releaseClaim(claimId);
    }

    @GetMapping("/shelters")
    public List<Shelter> listShelters(
            @RequestParam(required = false) String zone,
            @RequestParam(required = false) UrgencyLevel urgency,
            @RequestParam(required = false) String q
    ) {
        return service.listShelters(zone, urgency, q);
    }

    @GetMapping("/shelters/{shelterId}")
    public Shelter getShelter(@PathVariable String shelterId) {
        return service.getShelter(shelterId);
    }

    @PostMapping("/shelters")
    public ResponseEntity<Shelter> createShelter(@Valid @RequestBody CreateShelterRequest req) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.createShelter(req));
    }

    @PatchMapping("/shelters/{shelterId}/needs")
    public Shelter updateShelterNeeds(
            @PathVariable String shelterId,
            @Valid @RequestBody UpdateShelterNeedsRequest req
    ) {
        return service.updateShelterNeeds(shelterId, req);
    }

    @GetMapping("/volunteers")
    public List<Volunteer> listVolunteers() {
        return service.listVolunteers();
    }

    @GetMapping("/volunteers/{volunteerId}")
    public Volunteer getVolunteer(@PathVariable String volunteerId) {
        return service.getVolunteer(volunteerId);
    }

    @PostMapping("/volunteers")
    public ResponseEntity<Volunteer> registerVolunteer(@Valid @RequestBody CreateVolunteerRequest req) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.registerVolunteer(req));
    }

    @PatchMapping("/volunteers/{volunteerId}/availability")
    public Volunteer updateVolunteerAvailability(
            @PathVariable String volunteerId,
            @Valid @RequestBody UpdateVolunteerAvailabilityRequest req
    ) {
        return service.updateVolunteerAvailability(volunteerId, req.availability());
    }

    @GetMapping("/volunteers/{volunteerId}/deliveries")
    public List<VolunteerClaim> getVolunteerDeliveries(@PathVariable String volunteerId) {
        return service.getVolunteerDeliveries(volunteerId);
    }

    @GetMapping("/admin/summary")
    public AdminSummaryResponse adminSummary() {
        return service.getAdminSummary();
    }

    @GetMapping("/admin/audit")
    public List<StockLedgerEntry> adminAudit() {
        return service.listAuditLog();
    }

    @PostMapping("/demo/simulate-race")
    public RaceSimulationResult simulateRace(
            @RequestParam String bundleId,
            @RequestParam String shelterId
    ) {
        return service.simulateRaceCondition(bundleId, shelterId);
    }

    @PostMapping("/demo/reset")
    public DashboardResponse resetDemo() {
        return service.resetDemoData();
    }

    @GetMapping("/export/audit.csv")
    public ResponseEntity<byte[]> exportAuditCsv() {
        byte[] csv = service.exportAuditCsv().getBytes(StandardCharsets.UTF_8);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_TYPE, "text/csv; charset=UTF-8")
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=blanket-run-audit.csv")
                .body(csv);
    }

    @GetMapping("/proofs/{key}")
    public ResponseEntity<byte[]> downloadProof(@PathVariable String key) {
        ProofStorageService.StoredProof proof = service.getProof(key)
                .orElseThrow(() -> new ResourceNotFoundException("Proof image not found: " + key));
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_TYPE, proof.contentType())
                .body(proof.data());
    }
}
