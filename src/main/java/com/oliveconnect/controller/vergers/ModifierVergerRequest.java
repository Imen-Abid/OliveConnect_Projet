package com.oliveconnect.controller.vergers;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record ModifierVergerRequest(
        @NotBlank String nom,
        @NotNull @Positive Double superficie,
        @NotNull @Positive Double rendementEstime) {
}
