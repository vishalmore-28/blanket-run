package com.wemakedevs.blanketrun.dto;

import com.wemakedevs.blanketrun.model.VolunteerAvailability;
import jakarta.validation.constraints.NotNull;

public record UpdateVolunteerAvailabilityRequest(
        @NotNull VolunteerAvailability availability
) {}
