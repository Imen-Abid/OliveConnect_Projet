package com.oliveconnect.controller.planification;

import jakarta.validation.constraints.NotNull;

public record MettreAJourDisponibiliteRequest(@NotNull Boolean disponible) {
}
