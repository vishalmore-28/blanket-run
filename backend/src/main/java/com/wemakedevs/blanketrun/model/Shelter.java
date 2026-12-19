package com.wemakedevs.blanketrun.model;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

@Entity
@Table(name = "shelters")
public class Shelter {

    @Id
    private String id;
    private String name;
    private String zone;
    private String contactPhone;
    private int blanketsNeeded;
    private int jacketsNeeded;
    private int blanketsFulfilled;
    private int jacketsFulfilled;

    @Enumerated(EnumType.STRING)
    private UrgencyLevel urgency;

    private String notes;
    private double latitude;
    private double longitude;
    private Instant updatedAt;

    public Shelter() {}

    public Shelter(
            String id,
            String name,
            String zone,
            String contactPhone,
            int blanketsNeeded,
            int jacketsNeeded,
            int blanketsFulfilled,
            int jacketsFulfilled,
            UrgencyLevel urgency,
            String notes,
            double latitude,
            double longitude,
            Instant updatedAt
    ) {
        this.id = id;
        this.name = name;
        this.zone = zone;
        this.contactPhone = contactPhone;
        this.blanketsNeeded = blanketsNeeded;
        this.jacketsNeeded = jacketsNeeded;
        this.blanketsFulfilled = blanketsFulfilled;
        this.jacketsFulfilled = jacketsFulfilled;
        this.urgency = urgency;
        this.notes = notes;
        this.latitude = latitude;
        this.longitude = longitude;
        this.updatedAt = updatedAt;
    }

    public int getRemainingBlanketsNeeded() {
        return Math.max(0, blanketsNeeded - blanketsFulfilled);
    }

    public int getRemainingJacketsNeeded() {
        return Math.max(0, jacketsNeeded - jacketsFulfilled);
    }

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }

    public String getZone() { return zone; }
    public void setZone(String zone) { this.zone = zone; }

    public String getContactPhone() { return contactPhone; }
    public void setContactPhone(String contactPhone) { this.contactPhone = contactPhone; }

    public int getBlanketsNeeded() { return blanketsNeeded; }
    public void setBlanketsNeeded(int blanketsNeeded) { this.blanketsNeeded = blanketsNeeded; }

    public int getJacketsNeeded() { return jacketsNeeded; }
    public void setJacketsNeeded(int jacketsNeeded) { this.jacketsNeeded = jacketsNeeded; }

    public int getBlanketsFulfilled() { return blanketsFulfilled; }
    public void setBlanketsFulfilled(int blanketsFulfilled) { this.blanketsFulfilled = blanketsFulfilled; }

    public int getJacketsFulfilled() { return jacketsFulfilled; }
    public void setJacketsFulfilled(int jacketsFulfilled) { this.jacketsFulfilled = jacketsFulfilled; }

    public UrgencyLevel getUrgency() { return urgency; }
    public void setUrgency(UrgencyLevel urgency) { this.urgency = urgency; }

    public String getNotes() { return notes; }
    public void setNotes(String notes) { this.notes = notes; }

    public double getLatitude() { return latitude; }
    public void setLatitude(double latitude) { this.latitude = latitude; }

    public double getLongitude() { return longitude; }
    public void setLongitude(double longitude) { this.longitude = longitude; }

    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
}
