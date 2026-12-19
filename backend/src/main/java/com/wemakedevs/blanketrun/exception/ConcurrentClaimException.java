package com.wemakedevs.blanketrun.exception;

public class ConcurrentClaimException extends RuntimeException {
    private final String bundleId;
    private final long expectedVersion;
    private final long currentVersion;
    private final String claimedBy;

    public ConcurrentClaimException(
            String message,
            String bundleId,
            long expectedVersion,
            long currentVersion,
            String claimedBy
    ) {
        super(message);
        this.bundleId = bundleId;
        this.expectedVersion = expectedVersion;
        this.currentVersion = currentVersion;
        this.claimedBy = claimedBy;
    }

    public String getBundleId() { return bundleId; }
    public long getExpectedVersion() { return expectedVersion; }
    public long getCurrentVersion() { return currentVersion; }
    public String getClaimedBy() { return claimedBy; }
}
