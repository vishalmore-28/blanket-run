package com.wemakedevs.blanketrun.store;

import com.wemakedevs.blanketrun.exception.BadRequestException;
import com.wemakedevs.blanketrun.exception.ConcurrentClaimException;
import com.wemakedevs.blanketrun.exception.ResourceNotFoundException;
import com.wemakedevs.blanketrun.model.BundleStatus;
import com.wemakedevs.blanketrun.model.CollectionPoint;
import com.wemakedevs.blanketrun.model.DonationBundle;
import com.wemakedevs.blanketrun.model.Shelter;
import com.wemakedevs.blanketrun.model.StockLedgerEntry;
import com.wemakedevs.blanketrun.model.Volunteer;
import com.wemakedevs.blanketrun.model.VolunteerClaim;
import com.wemakedevs.blanketrun.store.jpa.CollectionPointJpaRepo;
import com.wemakedevs.blanketrun.store.jpa.DonationBundleJpaRepo;
import com.wemakedevs.blanketrun.store.jpa.ShelterJpaRepo;
import com.wemakedevs.blanketrun.store.jpa.StockLedgerJpaRepo;
import com.wemakedevs.blanketrun.store.jpa.VolunteerClaimJpaRepo;
import com.wemakedevs.blanketrun.store.jpa.VolunteerJpaRepo;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

@Repository
@Profile("!aws")
public class JpaInventoryStore implements InventoryStore {

    private final CollectionPointJpaRepo collectionPointRepo;
    private final DonationBundleJpaRepo bundleRepo;
    private final ShelterJpaRepo shelterRepo;
    private final VolunteerJpaRepo volunteerRepo;
    private final VolunteerClaimJpaRepo claimRepo;
    private final StockLedgerJpaRepo ledgerRepo;

    public JpaInventoryStore(
            CollectionPointJpaRepo collectionPointRepo,
            DonationBundleJpaRepo bundleRepo,
            ShelterJpaRepo shelterRepo,
            VolunteerJpaRepo volunteerRepo,
            VolunteerClaimJpaRepo claimRepo,
            StockLedgerJpaRepo ledgerRepo
    ) {
        this.collectionPointRepo = collectionPointRepo;
        this.bundleRepo = bundleRepo;
        this.shelterRepo = shelterRepo;
        this.volunteerRepo = volunteerRepo;
        this.claimRepo = claimRepo;
        this.ledgerRepo = ledgerRepo;
    }

    @Override
    public String storageBackendName() {
        return "H2 File Database (Atomic SQL Optimistic Locking)";
    }

    @Override
    public List<CollectionPoint> findAllCollectionPoints() {
        return collectionPointRepo.findAll();
    }

    @Override
    public CollectionPoint saveCollectionPoint(CollectionPoint point) {
        return collectionPointRepo.save(point);
    }

    @Override
    public List<DonationBundle> findAllBundles() {
        return bundleRepo.findAll();
    }

    @Override
    public Optional<DonationBundle> findBundleById(String id) {
        return bundleRepo.findById(id);
    }

    @Override
    public DonationBundle saveBundle(DonationBundle bundle) {
        return bundleRepo.save(bundle);
    }

    @Override
    @Transactional
    public DonationBundle atomicTransitionBundle(
            String bundleId,
            long expectedVersion,
            BundleStatus expectedStatus,
            BundleStatus newStatus,
            String claimedByVolunteer,
            String targetShelterId
    ) {
        int updated = bundleRepo.atomicTransition(
                bundleId,
                expectedVersion,
                expectedStatus,
                newStatus,
                claimedByVolunteer,
                targetShelterId,
                Instant.now()
        );
        if (updated == 0) {
            throwConflict(bundleId, expectedVersion);
        }
        return bundleRepo.findById(bundleId)
                .orElseThrow(() -> new ResourceNotFoundException("Bundle not found after update: " + bundleId));
    }

    @Override
    @Transactional
    public DonationBundle atomicSplitDecrement(
            String bundleId,
            long expectedVersion,
            int claimBlankets,
            int claimJackets
    ) {
        int updated = bundleRepo.atomicSplitDecrement(
                bundleId,
                expectedVersion,
                claimBlankets,
                claimJackets,
                Instant.now()
        );
        if (updated == 0) {
            DonationBundle latest = bundleRepo.findById(bundleId)
                    .orElseThrow(() -> new ResourceNotFoundException("Bundle not found: " + bundleId));
            if (latest.getVersion() == expectedVersion && latest.getStatus() == BundleStatus.AVAILABLE) {
                throw new BadRequestException("Requested split exceeds remaining stock ("
                        + latest.getBlanketCount() + " blankets, " + latest.getJacketCount() + " jackets).");
            }
            throwConflict(bundleId, expectedVersion);
        }
        return bundleRepo.findById(bundleId)
                .orElseThrow(() -> new ResourceNotFoundException("Bundle not found after split: " + bundleId));
    }

    private void throwConflict(String bundleId, long expectedVersion) {
        DonationBundle latest = bundleRepo.findById(bundleId)
                .orElseThrow(() -> new ResourceNotFoundException("Bundle not found: " + bundleId));
        String holder = latest.getClaimedByVolunteer() != null ? latest.getClaimedByVolunteer() : "another volunteer";
        throw new ConcurrentClaimException(
                "Stock changed before your request! Bundle '" + latest.getTitle()
                        + "' is now " + latest.getStatus() + " (assigned to " + holder + ").",
                bundleId,
                expectedVersion,
                latest.getVersion(),
                holder
        );
    }

    @Override
    public List<Shelter> findAllShelters() {
        return shelterRepo.findAll();
    }

    @Override
    public Optional<Shelter> findShelterById(String id) {
        return shelterRepo.findById(id);
    }

    @Override
    public Shelter saveShelter(Shelter shelter) {
        return shelterRepo.save(shelter);
    }

    @Override
    public List<Volunteer> findAllVolunteers() {
        return volunteerRepo.findAll();
    }

    @Override
    public Optional<Volunteer> findVolunteerById(String id) {
        return volunteerRepo.findById(id);
    }

    @Override
    public Volunteer saveVolunteer(Volunteer volunteer) {
        return volunteerRepo.save(volunteer);
    }

    @Override
    public List<VolunteerClaim> findAllClaims() {
        return claimRepo.findAll();
    }

    @Override
    public Optional<VolunteerClaim> findClaimById(String id) {
        return claimRepo.findById(id);
    }

    @Override
    public VolunteerClaim saveClaim(VolunteerClaim claim) {
        return claimRepo.save(claim);
    }

    @Override
    public List<StockLedgerEntry> findAllLedgerEntries() {
        return ledgerRepo.findAll();
    }

    @Override
    public StockLedgerEntry saveLedgerEntry(StockLedgerEntry entry) {
        return ledgerRepo.save(entry);
    }

    @Override
    @Transactional
    public void clearAllForReset() {
        ledgerRepo.deleteAllInBatch();
        claimRepo.deleteAllInBatch();
        volunteerRepo.deleteAllInBatch();
        bundleRepo.deleteAllInBatch();
        shelterRepo.deleteAllInBatch();
        collectionPointRepo.deleteAllInBatch();
    }
}
