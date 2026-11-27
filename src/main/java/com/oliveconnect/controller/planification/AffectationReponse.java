package com.oliveconnect.controller.planification;

import com.oliveconnect.entity.enums.StatutAffectation;
import com.oliveconnect.entity.planification.Affectation;

import java.time.LocalDate;

public record AffectationReponse(
        String idAffectation, LocalDate dateAffectation, StatutAffectation statutAffectation,
        Double quantite, String tourneeId, String ressourceId) {

    public static AffectationReponse depuis(Affectation affectation) {
        return new AffectationReponse(affectation.getIdAffectation(), affectation.getDateAffectation(),
                affectation.getStatutAffectation(), affectation.getQuantite(), affectation.getTourneeId(), affectation.getRessourceId());
    }
}
