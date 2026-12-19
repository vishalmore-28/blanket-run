package com.wemakedevs.blanketrun.dto;

import com.wemakedevs.blanketrun.model.AlertEvent;
import com.wemakedevs.blanketrun.model.StockLedgerEntry;

import java.util.List;
import java.util.Map;

public record AdminSummaryResponse(
        int totalDonations,
        int availableBundles,
        int claimedOrInTransitBundles,
        int activeDeliveries,
        int completedDeliveries,
        int verifiedDeliveries,
        int cancelledBundles,
        int totalBlanketsDonated,
        int totalBlanketsDelivered,
        int pendingShelterBlankets,
        int urgentSheltersCount,
        int registeredVolunteers,
        int availableVolunteers,
        int conflictsBlocked,
        Map<String, Integer> availableBlanketsByZone,
        List<VolunteerLeaderboardEntry> volunteerActivity,
        List<AlertEvent> recentAlerts,
        List<StockLedgerEntry> auditLog
) {}
