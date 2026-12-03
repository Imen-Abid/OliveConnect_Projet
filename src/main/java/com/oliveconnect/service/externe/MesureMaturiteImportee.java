package com.oliveconnect.service.externe;

import java.time.LocalDateTime;

/** Shape of one row in the simulated external maturite.json feed -- a pure deserialization target, not an entity. */
public record MesureMaturiteImportee(String capteurNom, String vergerNom, Double indiceMaturite, LocalDateTime dateMesure) {
}
