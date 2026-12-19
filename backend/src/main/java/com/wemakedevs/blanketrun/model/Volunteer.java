package com.wemakedevs.blanketrun.model;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

@Entity
@Table(name = "volunteers")
public class Volunteer {

    @Id
    private String id;
    private String name;
    private String zone;
    private String vehicleType;

    @Enumerated(EnumType.STRING)
    private VolunteerAvailability availability;

    private Instant createdAt;
    private Instant updatedAt;

    public Volunteer() {}

    public Volunteer(
            String id,
            String name,
            String zone,
            String vehicleType,
            VolunteerAvailability availability,
            Instant createdAt,
            Instant updatedAt
    ) {
        this.id = id;
        this.name = name;
        this.zone = zone;
        this.vehicleType = vehicleType;
        this.availability = availability;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
    }

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }

    public String getZone() { return zone; }
    public void setZone(String zone) { this.zone = zone; }

    public String getVehicleType() { return vehicleType; }
    public void setVehicleType(String vehicleType) { this.vehicleType = vehicleType; }

    public VolunteerAvailability getAvailability() { return availability; }
    public void setAvailability(VolunteerAvailability availability) { this.availability = availability; }

    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }

    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
}
