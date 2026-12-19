package com.wemakedevs.blanketrun.dto;

import com.wemakedevs.blanketrun.model.UrgencyLevel;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

public record UpdateShelterNeedsRequest(
        @NotNull @Min(0) Integer blanketsNeeded,
        @NotNull @Min(0) Integer jacketsNeeded,
        @NotNull UrgencyLevel urgency,
        String notes
) {}
