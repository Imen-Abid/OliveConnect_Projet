package com.oliveconnect.controller.vergers;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

/** longitude/latitude, not a nested GeoJSON object -- the request shape stays plain even though the entity stores a GeoJsonPoint (see VergerReponse). */
public record DeclarerVergerRequest(
        @NotBlank String nom,
        @NotNull Double longitude,
        @NotNull Double latitude,
        @NotNull @Positive Double superficie,
        @NotNull @Positive Double rendementEstime) {
}
