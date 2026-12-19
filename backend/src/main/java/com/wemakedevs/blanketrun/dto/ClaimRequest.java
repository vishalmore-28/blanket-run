package com.wemakedevs.blanketrun.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record ClaimRequest(
        @NotBlank String bundleId,
        @NotBlank String shelterId,
        @NotBlank String volunteerName,
        @NotNull @Min(0) Long expectedVersion
) {}
