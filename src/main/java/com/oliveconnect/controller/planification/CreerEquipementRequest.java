package com.oliveconnect.controller.planification;

import jakarta.validation.constraints.NotBlank;

public record CreerEquipementRequest(
        @NotBlank String reference,
        @NotBlank String type) {
}
