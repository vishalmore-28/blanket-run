package com.wemakedevs.blanketrun.dto;

import java.util.List;

public record RaceSimulationResult(
        String bundleId,
        String winnerVolunteer,
        String finalBundleStatus,
        int totalThreads,
        int successCount,
        int conflictCount,
        boolean passed,
        String concurrencyExplanation,
        List<AttemptOutcome> attempts
) {
    public record AttemptOutcome(
            String volunteerName,
            int httpStatus,
            String detail
    ) {}
}
