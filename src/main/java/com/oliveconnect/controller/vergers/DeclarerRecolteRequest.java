package com.oliveconnect.controller.vergers;

import com.oliveconnect.entity.enums.TypeRecolte;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import java.time.LocalDate;

public record DeclarerRecolteRequest(
        @NotBlank String vergerId,
        @NotNull LocalDate dateSouhaitee,
        @NotNull @Positive Double quantiteEstimee,
        @NotNull TypeRecolte typeRecolte,
        String commentaire) {
}
