package com.wemakedevs.blanketrun.dto;

public record VolunteerLeaderboardEntry(
        String volunteerName,
        int totalRuns,
        int deliveredRuns,
        int activeRuns,
        int blanketsMoved,
        int jacketsMoved,
        String badge
) {}
