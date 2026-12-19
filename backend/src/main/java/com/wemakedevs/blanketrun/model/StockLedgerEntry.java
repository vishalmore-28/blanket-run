package com.wemakedevs.blanketrun.model;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

@Entity
@Table(name = "stock_ledger")
public class StockLedgerEntry {

    @Id
    private String id;
    private String action;
    private String bundleId;
    private String shelterId;
    private String actor;
    private int blanketsDelta;
    private int jacketsDelta;
    private long lockVersion;
    private String detail;
    private Instant timestamp;

    public StockLedgerEntry() {}

    public StockLedgerEntry(
            String id,
            String action,
            String bundleId,
            String shelterId,
            String actor,
            int blanketsDelta,
            int jacketsDelta,
            long lockVersion,
            String detail,
            Instant timestamp
    ) {
        this.id = id;
        this.action = action;
        this.bundleId = bundleId;
        this.shelterId = shelterId;
        this.actor = actor;
        this.blanketsDelta = blanketsDelta;
        this.jacketsDelta = jacketsDelta;
        this.lockVersion = lockVersion;
        this.detail = detail;
        this.timestamp = timestamp;
    }

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }

    public String getAction() { return action; }
    public void setAction(String action) { this.action = action; }

    public String getBundleId() { return bundleId; }
    public void setBundleId(String bundleId) { this.bundleId = bundleId; }

    public String getShelterId() { return shelterId; }
    public void setShelterId(String shelterId) { this.shelterId = shelterId; }

    public String getActor() { return actor; }
    public void setActor(String actor) { this.actor = actor; }

    public int getBlanketsDelta() { return blanketsDelta; }
    public void setBlanketsDelta(int blanketsDelta) { this.blanketsDelta = blanketsDelta; }

    public int getJacketsDelta() { return jacketsDelta; }
    public void setJacketsDelta(int jacketsDelta) { this.jacketsDelta = jacketsDelta; }

    public long getLockVersion() { return lockVersion; }
    public void setLockVersion(long lockVersion) { this.lockVersion = lockVersion; }

    public String getDetail() { return detail; }
    public void setDetail(String detail) { this.detail = detail; }

    public Instant getTimestamp() { return timestamp; }
    public void setTimestamp(Instant timestamp) { this.timestamp = timestamp; }
}
