package com.oliveconnect.controller.planification;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record EnregistrerQuantiteRequest(@NotNull @Positive Double quantiteReelle) {
}
