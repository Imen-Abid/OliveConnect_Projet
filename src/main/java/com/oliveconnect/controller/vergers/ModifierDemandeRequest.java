package com.oliveconnect.controller.vergers;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import java.time.LocalDate;

public record ModifierDemandeRequest(
        @NotNull LocalDate dateSouhaitee,
        @NotNull @Positive Double quantiteEstimee,
        String commentaire) {
}
