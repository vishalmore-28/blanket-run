package com.wemakedevs.blanketrun.model;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.time.Instant;

@Entity
@Table(name = "donation_bundles")
public class DonationBundle {

    @Id
    private String id;
    private String collectionPointId;
    private String title;
    private int blanketCount;
    private int jacketCount;
    private int thermalCount;

    @Enumerated(EnumType.STRING)
    private BundleStatus status;

    private String claimedByVolunteer;
    private String targetShelterId;

    @Version
    private long version;

    private Instant updatedAt;

    public DonationBundle() {}

    public DonationBundle(
            String id,
            String collectionPointId,
            String title,
            int blanketCount,
            int jacketCount,
            int thermalCount,
            BundleStatus status,
            String claimedByVolunteer,
            String targetShelterId,
            long version,
            Instant updatedAt
    ) {
        this.id = id;
        this.collectionPointId = collectionPointId;
        this.title = title;
        this.blanketCount = blanketCount;
        this.jacketCount = jacketCount;
        this.thermalCount = thermalCount;
        this.status = status;
        this.claimedByVolunteer = claimedByVolunteer;
        this.targetShelterId = targetShelterId;
        this.version = version;
        this.updatedAt = updatedAt;
    }

    public int getTotalItems() {
        return blanketCount + jacketCount + thermalCount;
    }

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }

    public String getCollectionPointId() { return collectionPointId; }
    public void setCollectionPointId(String collectionPointId) { this.collectionPointId = collectionPointId; }

    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }

    public int getBlanketCount() { return blanketCount; }
    public void setBlanketCount(int blanketCount) { this.blanketCount = blanketCount; }

    public int getJacketCount() { return jacketCount; }
    public void setJacketCount(int jacketCount) { this.jacketCount = jacketCount; }

    public int getThermalCount() { return thermalCount; }
    public void setThermalCount(int thermalCount) { this.thermalCount = thermalCount; }

    public BundleStatus getStatus() { return status; }
    public void setStatus(BundleStatus status) { this.status = status; }

    public String getClaimedByVolunteer() { return claimedByVolunteer; }
    public void setClaimedByVolunteer(String claimedByVolunteer) { this.claimedByVolunteer = claimedByVolunteer; }

    public String getTargetShelterId() { return targetShelterId; }
    public void setTargetShelterId(String targetShelterId) { this.targetShelterId = targetShelterId; }

    public long getVersion() { return version; }
    public void setVersion(long version) { this.version = version; }

    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
}
