package com.oliveconnect.controller.vergers;

import com.oliveconnect.entity.enums.TypeAlerte;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record SignalerProblemeRequest(
        @NotBlank String vergerId,
        @NotNull TypeAlerte type,
        String description,
        Double longitude,
        Double latitude) {
}
