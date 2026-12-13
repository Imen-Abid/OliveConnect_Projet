package com.oliveconnect.controller.planification;

import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/** RL02-RL05: every field optional; only those of the resource's type are used. */
public record ModifierRessourceRequest(
        @Size(max = 60) String reference, @Size(max = 500) String description,
        @Size(max = 80) String nom, @Size(max = 80) String prenom, @Size(max = 80) String role,
        @Size(max = 40) String immatriculation, @Positive Double capacite, @Size(max = 80) String type) {
}
