package com.wemakedevs.blanketrun.store;

import com.wemakedevs.blanketrun.model.BundleStatus;
import com.wemakedevs.blanketrun.model.CollectionPoint;
import com.wemakedevs.blanketrun.model.DonationBundle;
import com.wemakedevs.blanketrun.model.Shelter;
import com.wemakedevs.blanketrun.model.StockLedgerEntry;
import com.wemakedevs.blanketrun.model.Volunteer;
import com.wemakedevs.blanketrun.model.VolunteerClaim;

import java.util.List;
import java.util.Optional;

public interface InventoryStore {

    String storageBackendName();

    List<CollectionPoint> findAllCollectionPoints();
    CollectionPoint saveCollectionPoint(CollectionPoint point);

    List<DonationBundle> findAllBundles();
    Optional<DonationBundle> findBundleById(String id);
    DonationBundle saveBundle(DonationBundle bundle);

    DonationBundle atomicTransitionBundle(
            String bundleId,
            long expectedVersion,
            BundleStatus expectedStatus,
            BundleStatus newStatus,
            String claimedByVolunteer,
            String targetShelterId
    );

    DonationBundle atomicSplitDecrement(
            String bundleId,
            long expectedVersion,
            int claimBlankets,
            int claimJackets
    );

    List<Shelter> findAllShelters();
    Optional<Shelter> findShelterById(String id);
    Shelter saveShelter(Shelter shelter);

    List<Volunteer> findAllVolunteers();
    Optional<Volunteer> findVolunteerById(String id);
    Volunteer saveVolunteer(Volunteer volunteer);

    List<VolunteerClaim> findAllClaims();
    Optional<VolunteerClaim> findClaimById(String id);
    VolunteerClaim saveClaim(VolunteerClaim claim);

    List<StockLedgerEntry> findAllLedgerEntries();
    StockLedgerEntry saveLedgerEntry(StockLedgerEntry entry);

    void clearAllForReset();
}
