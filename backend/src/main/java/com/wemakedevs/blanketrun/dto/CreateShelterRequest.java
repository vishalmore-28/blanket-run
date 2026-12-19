package com.wemakedevs.blanketrun.dto;

import com.wemakedevs.blanketrun.model.UrgencyLevel;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record CreateShelterRequest(
        @NotBlank String name,
        @NotBlank String zone,
        @NotBlank String contactPhone,
        @NotNull @Min(0) Integer blanketsNeeded,
        @NotNull @Min(0) Integer jacketsNeeded,
        @NotNull UrgencyLevel urgency,
        String notes,
        Double latitude,
        Double longitude
) {}
