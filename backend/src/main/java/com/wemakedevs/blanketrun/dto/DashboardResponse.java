package com.wemakedevs.blanketrun.dto;

import com.wemakedevs.blanketrun.model.AlertEvent;
import com.wemakedevs.blanketrun.model.CollectionPoint;
import com.wemakedevs.blanketrun.model.DonationBundle;
import com.wemakedevs.blanketrun.model.Shelter;
import com.wemakedevs.blanketrun.model.StockLedgerEntry;
import com.wemakedevs.blanketrun.model.Volunteer;
import com.wemakedevs.blanketrun.model.VolunteerClaim;

import java.util.List;

public record DashboardResponse(
        List<CollectionPoint> collectionPoints,
        List<DonationBundle> bundles,
        List<Shelter> shelters,
        List<Volunteer> volunteers,
        List<VolunteerClaim> claims,
        List<AlertEvent> alerts,
        List<DispatchRecommendation> recommendations,
        List<StockLedgerEntry> ledger,
        List<VolunteerLeaderboardEntry> leaderboard,
        Stats stats,
        AwsModeInfo awsInfo
) {
    public record Stats(
            int availableBundles,
            int activeRuns,
            int deliveredRuns,
            int verifiedRuns,
            int rerouteAlerts,
            int totalBlanketsAvailable,
            int totalUnmetShelterBlankets,
            int conflictsBlocked
    ) {}

    public record AwsModeInfo(
            String mode,
            String storageBackend,
            String messagingBackend,
            String proofBucketBackend,
            String javaRuntime
    ) {}
}
