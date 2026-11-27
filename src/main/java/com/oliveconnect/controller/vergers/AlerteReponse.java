package com.oliveconnect.controller.vergers;

import com.oliveconnect.entity.enums.StatutAlerte;
import com.oliveconnect.entity.enums.TypeAlerte;
import com.oliveconnect.entity.vergers.Alerte;

import java.time.LocalDateTime;

public record AlerteReponse(
        String id, TypeAlerte typeAlerte, String description, LocalDateTime dateSignalement,
        StatutAlerte statutAlerte, String vergerId, Double longitude, Double latitude, String responsableCollecteId) {

    public static AlerteReponse depuis(Alerte alerte) {
        Double longitude = alerte.getLocalisation() != null ? alerte.getLocalisation().getX() : null;
        Double latitude = alerte.getLocalisation() != null ? alerte.getLocalisation().getY() : null;
        return new AlerteReponse(alerte.getId(), alerte.getTypeAlerte(), alerte.getDescription(), alerte.getDateSignalement(),
                alerte.getStatutAlerte(), alerte.getVergerId(), longitude, latitude, alerte.getResponsableCollecteId());
    }
}
