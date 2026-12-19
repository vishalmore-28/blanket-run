package com.wemakedevs.blanketrun.dto;

import jakarta.validation.constraints.NotBlank;

public record RerouteRequest(
        @NotBlank String newShelterId
) {}
