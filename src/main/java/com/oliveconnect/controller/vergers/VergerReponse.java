package com.oliveconnect.controller.vergers;

import com.oliveconnect.entity.enums.StatutVerger;
import com.oliveconnect.entity.vergers.Verger;

public record VergerReponse(
        String id, String nom, Double longitude, Double latitude,
        Double superficie, Double rendementEstime, StatutVerger statutVerger, String agriculteurId) {

    public static VergerReponse depuis(Verger verger) {
        Double longitude = verger.getLocalisation() != null ? verger.getLocalisation().getX() : null;
        Double latitude = verger.getLocalisation() != null ? verger.getLocalisation().getY() : null;
        return new VergerReponse(verger.getId(), verger.getNom(), longitude, latitude,
                verger.getSuperficie(), verger.getRendementEstime(), verger.getStatutVerger(), verger.getAgriculteurId());
    }
}
