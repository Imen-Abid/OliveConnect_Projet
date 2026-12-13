package com.oliveconnect.controller.planification;

import com.oliveconnect.entity.enums.StatutAffectation;
import com.oliveconnect.entity.enums.StatutTournee;
import com.oliveconnect.service.planification.AffectationService;

import java.time.LocalDate;

/** RL03 "suivre" and RL11: one use of a resource with its tournée. */
public record UtilisationRessourceReponse(String affectationId, LocalDate date, StatutAffectation statutAffectation,
                                          String tourneeId, LocalDate datePrevue, StatutTournee statutTournee) {

    public static UtilisationRessourceReponse depuis(AffectationService.Utilisation u) {
        var a = u.affectation();
        var t = u.tournee();
        return new UtilisationRessourceReponse(a.getIdAffectation(), a.getDateAffectation(), a.getStatutAffectation(),
                a.getTourneeId(), t != null ? t.getDatePrevue() : null, t != null ? t.getStatutTournee() : null);
    }
}
