package com.oliveconnect.controller.planification;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** RL11: back in service, or out of service with an optional reason (leave, breakdown, maintenance...). */
public record MettreAJourDisponibiliteRequest(@NotNull Boolean disponible, @Size(max = 300) String motif) {
}
