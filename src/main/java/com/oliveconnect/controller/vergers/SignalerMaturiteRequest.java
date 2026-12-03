package com.oliveconnect.controller.vergers;

import jakarta.validation.constraints.NotBlank;

/** longitude/latitude are nullable on purpose -- Alerte.localisation falls back to the verger's own position when the device has no GPS fix (see Alerte.java). */
public record SignalerMaturiteRequest(
        @NotBlank String vergerId,
        String description,
        Double longitude,
        Double latitude) {
}
