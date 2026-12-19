package com.wemakedevs.blanketrun.dto;

public record DispatchRecommendation(
        String bundleId,
        String bundleTitle,
        String collectionPointId,
        String collectionPointName,
        String shelterId,
        String shelterName,
        String urgency,
        int bundleBlankets,
        int bundleJackets,
        int shelterRemainingBlankets,
        double distanceKm,
        int etaMinutes,
        int matchScore,
        String reason
) {}
