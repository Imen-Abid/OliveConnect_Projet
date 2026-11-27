package com.oliveconnect.controller.pressoirs;

import com.oliveconnect.entity.enums.StatutPressoir;
import com.oliveconnect.entity.pressoirs.Pressoir;

public record PressoirReponse(
        String id, String nom, String location, String adresse,
        Double capaciteTotale, StatutPressoir statutPressoir, String responsableId) {

    public static PressoirReponse depuis(Pressoir pressoir) {
        return new PressoirReponse(pressoir.getId(), pressoir.getNom(), pressoir.getLocation(), pressoir.getAdresse(),
                pressoir.getCapaciteTotale(), pressoir.getStatutPressoir(), pressoir.getResponsableId());
    }
}
