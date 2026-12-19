package com.wemakedevs.blanketrun.model;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "collection_points")
public class CollectionPoint {

    @Id
    private String id;
    private String name;
    private String zone;
    private String address;
    private String volunteerLead;
    private String openHours;
    private double latitude;
    private double longitude;

    public CollectionPoint() {}

    public CollectionPoint(
            String id,
            String name,
            String zone,
            String address,
            String volunteerLead,
            String openHours,
            double latitude,
            double longitude
    ) {
        this.id = id;
        this.name = name;
        this.zone = zone;
        this.address = address;
        this.volunteerLead = volunteerLead;
        this.openHours = openHours;
        this.latitude = latitude;
        this.longitude = longitude;
    }

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }

    public String getZone() { return zone; }
    public void setZone(String zone) { this.zone = zone; }

    public String getAddress() { return address; }
    public void setAddress(String address) { this.address = address; }

    public String getVolunteerLead() { return volunteerLead; }
    public void setVolunteerLead(String volunteerLead) { this.volunteerLead = volunteerLead; }

    public String getOpenHours() { return openHours; }
    public void setOpenHours(String openHours) { this.openHours = openHours; }

    public double getLatitude() { return latitude; }
    public void setLatitude(double latitude) { this.latitude = latitude; }

    public double getLongitude() { return longitude; }
    public void setLongitude(double longitude) { this.longitude = longitude; }
}
