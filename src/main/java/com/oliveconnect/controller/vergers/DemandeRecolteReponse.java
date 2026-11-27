package com.oliveconnect.controller.vergers;

import com.oliveconnect.entity.enums.StatutDemande;
import com.oliveconnect.entity.enums.TypeRecolte;
import com.oliveconnect.entity.vergers.DemandeRecolte;

import java.time.LocalDate;

public record DemandeRecolteReponse(
        String id, LocalDate dateDemande, LocalDate dateSouhaitee, Double quantiteEstimee,
        TypeRecolte typeRecolte, StatutDemande statutRecolte, String commentaire,
        String vergerId, String agriculteurId, String responsableCollecteId, String tourneeId) {

    public static DemandeRecolteReponse depuis(DemandeRecolte demande) {
        return new DemandeRecolteReponse(demande.getId(), demande.getDateDemande(), demande.getDateSouhaitee(),
                demande.getQuantiteEstimee(), demande.getTypeRecolte(), demande.getStatutRecolte(), demande.getCommentaire(),
                demande.getVergerId(), demande.getAgriculteurId(), demande.getResponsableCollecteId(), demande.getTourneeId());
    }
}
