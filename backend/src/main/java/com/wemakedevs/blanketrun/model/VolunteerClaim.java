package com.wemakedevs.blanketrun.model;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

@Entity
@Table(name = "volunteer_claims")
public class VolunteerClaim {

    @Id
    private String id;
    private String bundleId;
    private String collectionPointId;
    private String volunteerName;
    private String shelterId;

    @Enumerated(EnumType.STRING)
    private ClaimStatus status;

    private int blanketsCount;
    private int jacketsCount;
    private int thermalsCount;

    private String alertReason;
    private String suggestedShelterId;
    private String suggestedShelterName;

    private String proofKey;
    private String proofFilename;
    private String proofContentType;
    private long proofSizeBytes;

    private boolean verifiedByAdmin;
    private String verifiedBy;
    private Instant verifiedAt;

    private Instant createdAt;
    private Instant updatedAt;

    public VolunteerClaim() {}

    public VolunteerClaim(
            String id,
            String bundleId,
            String collectionPointId,
            String volunteerName,
            String shelterId,
            ClaimStatus status,
            int blanketsCount,
            int jacketsCount,
            int thermalsCount,
            String alertReason,
            String suggestedShelterId,
            String suggestedShelterName,
            String proofKey,
            Instant createdAt,
            Instant updatedAt
    ) {
        this.id = id;
        this.bundleId = bundleId;
        this.collectionPointId = collectionPointId;
        this.volunteerName = volunteerName;
        this.shelterId = shelterId;
        this.status = status;
        this.blanketsCount = blanketsCount;
        this.jacketsCount = jacketsCount;
        this.thermalsCount = thermalsCount;
        this.alertReason = alertReason;
        this.suggestedShelterId = suggestedShelterId;
        this.suggestedShelterName = suggestedShelterName;
        this.proofKey = proofKey;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
    }

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }

    public String getBundleId() { return bundleId; }
    public void setBundleId(String bundleId) { this.bundleId = bundleId; }

    public String getCollectionPointId() { return collectionPointId; }
    public void setCollectionPointId(String collectionPointId) { this.collectionPointId = collectionPointId; }

    public String getVolunteerName() { return volunteerName; }
    public void setVolunteerName(String volunteerName) { this.volunteerName = volunteerName; }

    public String getShelterId() { return shelterId; }
    public void setShelterId(String shelterId) { this.shelterId = shelterId; }

    public ClaimStatus getStatus() { return status; }
    public void setStatus(ClaimStatus status) { this.status = status; }

    public int getBlanketsCount() { return blanketsCount; }
    public void setBlanketsCount(int blanketsCount) { this.blanketsCount = blanketsCount; }

    public int getJacketsCount() { return jacketsCount; }
    public void setJacketsCount(int jacketsCount) { this.jacketsCount = jacketsCount; }

    public int getThermalsCount() { return thermalsCount; }
    public void setThermalsCount(int thermalsCount) { this.thermalsCount = thermalsCount; }

    public String getAlertReason() { return alertReason; }
    public void setAlertReason(String alertReason) { this.alertReason = alertReason; }

    public String getSuggestedShelterId() { return suggestedShelterId; }
    public void setSuggestedShelterId(String suggestedShelterId) { this.suggestedShelterId = suggestedShelterId; }

    public String getSuggestedShelterName() { return suggestedShelterName; }
    public void setSuggestedShelterName(String suggestedShelterName) { this.suggestedShelterName = suggestedShelterName; }

    public String getProofKey() { return proofKey; }
    public void setProofKey(String proofKey) { this.proofKey = proofKey; }

    public String getProofFilename() { return proofFilename; }
    public void setProofFilename(String proofFilename) { this.proofFilename = proofFilename; }

    public String getProofContentType() { return proofContentType; }
    public void setProofContentType(String proofContentType) { this.proofContentType = proofContentType; }

    public long getProofSizeBytes() { return proofSizeBytes; }
    public void setProofSizeBytes(long proofSizeBytes) { this.proofSizeBytes = proofSizeBytes; }

    public boolean isVerifiedByAdmin() { return verifiedByAdmin; }
    public void setVerifiedByAdmin(boolean verifiedByAdmin) { this.verifiedByAdmin = verifiedByAdmin; }

    public String getVerifiedBy() { return verifiedBy; }
    public void setVerifiedBy(String verifiedBy) { this.verifiedBy = verifiedBy; }

    public Instant getVerifiedAt() { return verifiedAt; }
    public void setVerifiedAt(Instant verifiedAt) { this.verifiedAt = verifiedAt; }

    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }

    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
}
