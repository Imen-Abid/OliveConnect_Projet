package com.oliveconnect.service.externe;

import java.time.LocalDateTime;

/** Shape of one row in the simulated external meteo.json feed -- a pure deserialization target, not an entity. */
public record MesureMeteoImportee(String sourceNom, Double temperature, Double humidite,
                                   Double precipitation, LocalDateTime dateMesure) {
}
