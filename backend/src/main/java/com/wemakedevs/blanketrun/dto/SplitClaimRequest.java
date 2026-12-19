package com.wemakedevs.blanketrun.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record SplitClaimRequest(
        @NotBlank String bundleId,
        @NotBlank String shelterId,
        @NotBlank String volunteerName,
        @Min(0) int claimBlankets,
        @Min(0) int claimJackets,
        @NotNull @Min(0) Long expectedVersion
) {}
