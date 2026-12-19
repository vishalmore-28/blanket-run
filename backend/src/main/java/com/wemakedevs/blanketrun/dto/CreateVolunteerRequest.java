package com.wemakedevs.blanketrun.dto;

import jakarta.validation.constraints.NotBlank;

public record CreateVolunteerRequest(
        @NotBlank String name,
        @NotBlank String zone,
        @NotBlank String vehicleType
) {}
