package com.oliveconnect.controller.planification;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** CE06: a progress message, or why a collecte could not be done. */
public record MessageRequest(@NotBlank @Size(max = 500) String message) {
}
