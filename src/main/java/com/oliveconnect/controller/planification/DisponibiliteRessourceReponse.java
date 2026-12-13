package com.oliveconnect.controller.planification;

import com.oliveconnect.entity.enums.StatutTournee;
import com.oliveconnect.service.planification.AffectationService;

import java.time.LocalDate;

/** RL07: a resource on a given day -- free, or why not (out of service, or on which tournée). */
public record DisponibiliteRessourceReponse(RessourceReponse ressource, LocalDate date, boolean libre, String motif,
                                            String tourneeId, StatutTournee statutTournee) {

    public static DisponibiliteRessourceReponse depuis(AffectationService.DisponibiliteJour d, LocalDate date) {
        return new DisponibiliteRessourceReponse(RessourceReponse.depuis(d.ressource()), date, d.libre(), d.motif(),
                d.tournee() != null ? d.tournee().getId() : null,
                d.tournee() != null ? d.tournee().getStatutTournee() : null);
    }
}
