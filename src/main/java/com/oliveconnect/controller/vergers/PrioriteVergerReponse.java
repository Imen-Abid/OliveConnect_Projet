package com.oliveconnect.controller.vergers;

import com.oliveconnect.entity.enums.StatutVerger;
import com.oliveconnect.service.vergers.PrioriteService;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/** RC08 "Prioriser les vergers": one row of the ranking, highest score first. */
public record PrioriteVergerReponse(
        String vergerId, String vergerNom, StatutVerger statutVerger, String agriculteurId, String agriculteurNom,
        Double rendementEstime, Double indiceMaturite, LocalDateTime dateMesure,
        int demandesEnAttente, int demandesAPlanifier, int demandesUrgentes, double quantiteOuverte,
        LocalDate prochaineDateSouhaitee, int score, List<String> motifs) {

    public static PrioriteVergerReponse depuis(PrioriteService.PrioriteVerger p) {
        return new PrioriteVergerReponse(p.verger().getId(), p.verger().getNom(), p.verger().getStatutVerger(),
                p.verger().getAgriculteurId(), p.agriculteurNom(), p.verger().getRendementEstime(),
                p.indiceMaturite(), p.dateMesure(), p.demandesEnAttente(), p.demandesAPlanifier(), p.demandesUrgentes(),
                p.quantiteOuverte(), p.prochaineDateSouhaitee(), p.score(), p.motifs());
    }
}
