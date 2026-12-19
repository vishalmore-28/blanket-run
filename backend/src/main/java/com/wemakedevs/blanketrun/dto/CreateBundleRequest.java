package com.wemakedevs.blanketrun.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;

public record CreateBundleRequest(
        @NotBlank String collectionPointId,
        @NotBlank String title,
        @Min(0) int blanketCount,
        @Min(0) int jacketCount,
        @Min(0) int thermalCount
) {}
