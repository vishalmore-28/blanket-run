package com.wemakedevs.blanketrun.service;

import com.wemakedevs.blanketrun.aws.NotificationService;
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
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.Map;

@Component
public class SeedDataInitializer implements CommandLineRunner {

    private final InventoryStore store;
    private final NotificationService notifications;

    public SeedDataInitializer(InventoryStore store, NotificationService notifications) {
        this.store = store;
        this.notifications = notifications;
    }

    @Override
    public void run(String... args) {
        if (!store.findAllCollectionPoints().isEmpty()) {
            return;
        }
        seed();
    }

    public void seed() {
        Instant now = Instant.now();

        store.saveCollectionPoint(new CollectionPoint(
                "cp-north",
                "North Campus Gate Hub",
                "North Zone",
                "Block B Lobby, University Road",
                "Ananya Sharma",
                "07:00 - 22:00 IST",
                28.6889,
                77.2090
        ));
        store.saveCollectionPoint(new CollectionPoint(
                "cp-central",
                "Central Metro Community Desk",
                "Central Zone",
                "Exit 3, Rajiv Chowk Concourse",
                "Vikram Nair",
                "08:00 - 21:00 IST",
                28.6328,
                77.2197
        ));
        store.saveCollectionPoint(new CollectionPoint(
                "cp-east",
                "East Tech Park Dropoff",
                "East Zone",
                "Tower 2 Atrium, Sector 18",
                "Priya Kulkarni",
                "09:00 - 20:00 IST",
                28.5708,
                77.3271
        ));

        store.saveShelter(new Shelter(
                "sh-yamuna",
                "Yamuna Night Shelter #4",
                "East Zone",
                "+91-98110-22104",
                45,
                20,
                10,
                5,
                UrgencyLevel.CRITICAL,
                "Cold wave alert: outdoor beds added near riverfront.",
                28.6512,
                77.2489,
                now
        ));
        store.saveShelter(new Shelter(
                "sh-sarai",
                "Sarai Kale Khan Rain Basera",
                "Central Zone",
                "+91-98110-33412",
                30,
                15,
                5,
                3,
                UrgencyLevel.HIGH,
                "Night arrivals peaking after 9 PM trains.",
                28.5892,
                77.2588,
                now
        ));
        store.saveShelter(new Shelter(
                "sh-kashmere",
                "Kashmere Gate Family Camp",
                "North Zone",
                "+91-98110-77890",
                20,
                12,
                8,
                4,
                UrgencyLevel.NORMAL,
                "Children jackets and woollen blankets appreciated.",
                28.6675,
                77.2282,
                now
        ));

        store.saveVolunteer(new Volunteer(
                "vol-1",
                "Siddharth Verma",
                "Central Zone",
                "Hatchback",
                VolunteerAvailability.BUSY,
                now.minusSeconds(7200),
                now.minusSeconds(300)
        ));
        store.saveVolunteer(new Volunteer(
                "vol-2",
                "Vishal More",
                "North Zone",
                "Two-Wheeler",
                VolunteerAvailability.AVAILABLE,
                now.minusSeconds(3600),
                now
        ));
        store.saveVolunteer(new Volunteer(
                "vol-3",
                "Meera Nair",
                "East Zone",
                "SUV",
                VolunteerAvailability.AVAILABLE,
                now.minusSeconds(1800),
                now
        ));

        store.saveBundle(new DonationBundle(
                "bnd-101",
                "cp-north",
                "Heavy Wool Blanket Pack A",
                20,
                6,
                10,
                BundleStatus.AVAILABLE,
                null,
                null,
                0L,
                now
        ));
        store.saveBundle(new DonationBundle(
                "bnd-102",
                "cp-central",
                "Puffer Jackets & Quilts Crate",
                15,
                12,
                8,
                BundleStatus.AVAILABLE,
                null,
                null,
                0L,
                now
        ));
        store.saveBundle(new DonationBundle(
                "bnd-103",
                "cp-east",
                "Thermal & Fleece Bundle C",
                12,
                8,
                16,
                BundleStatus.AVAILABLE,
                null,
                null,
                0L,
                now
        ));
        store.saveBundle(new DonationBundle(
                "bnd-104",
                "cp-north",
                "Fleece Blankets Batch D",
                18,
                4,
                6,
                BundleStatus.IN_TRANSIT,
                "Siddharth Verma",
                "sh-sarai",
                2L,
                now
        ));

        store.saveClaim(new VolunteerClaim(
                "clm-seed1",
                "bnd-104",
                "cp-north",
                "Siddharth Verma",
                "sh-sarai",
                ClaimStatus.IN_TRANSIT,
                18,
                4,
                6,
                null,
                null,
                null,
                null,
                now.minusSeconds(900),
                now.minusSeconds(300)
        ));

        store.saveLedgerEntry(new StockLedgerEntry(
                "ldg-seed1",
                "PICKUP_IN_TRANSIT",
                "bnd-104",
                "sh-sarai",
                "Siddharth Verma",
                -18,
                -4,
                2L,
                "Seed delivery en route from North Campus Gate Hub to Sarai Kale Khan Rain Basera",
                now.minusSeconds(300)
        ));

        notifications.publishAlert(
                "SYSTEM_READY",
                "Blanket Run initialized: 3 hubs, 3 shelters, 3 volunteers, 4 bundles.",
                Map.of("backend", store.storageBackendName())
        );
    }
}
