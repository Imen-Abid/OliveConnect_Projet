package com.oliveconnect.controller.planification;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

import java.util.List;

/** RL08-RL10 from the calendar: several resources for one tournée, all or nothing. */
public record AffecterLotRequest(@NotBlank String tourneeId, @NotEmpty @Size(max = 50) List<String> ressourceIds) {
}
