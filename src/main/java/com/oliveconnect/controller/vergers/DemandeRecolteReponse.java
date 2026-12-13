package com.oliveconnect.controller.vergers;

import com.oliveconnect.entity.enums.StatutDemande;
import com.oliveconnect.entity.enums.TypeRecolte;
import com.oliveconnect.entity.vergers.DemandeRecolte;
import com.oliveconnect.service.vergers.PrioriteService;

import java.time.LocalDate;

public record DemandeRecolteReponse(
        String id, LocalDate dateDemande, LocalDate dateSouhaitee, Double quantiteEstimee,
        TypeRecolte typeRecolte, StatutDemande statutRecolte, String commentaire,
        String vergerId, String agriculteurId, String responsableCollecteId, String tourneeId,
        String vergerNom, String agriculteurNom, Double indiceMaturite) {

    /** Without the display names: the caller already knows the verger (e.g. the agriculteur's own demandes). */
    public static DemandeRecolteReponse depuis(DemandeRecolte demande) {
        return new DemandeRecolteReponse(demande.getId(), demande.getDateDemande(), demande.getDateSouhaitee(),
                demande.getQuantiteEstimee(), demande.getTypeRecolte(), demande.getStatutRecolte(), demande.getCommentaire(),
                demande.getVergerId(), demande.getAgriculteurId(), demande.getResponsableCollecteId(), demande.getTourneeId(),
                null, null, null);
    }

    /**
     * With the verger's name, its agriculteur's "Prénom Nom" and the verger's latest
     * maturity, for screens listing other people's demandes (the ResponsableCollecte's
     * RC02/RC03/RC10), where bare ids mean nothing to the reader.
     */
    public static DemandeRecolteReponse depuis(PrioriteService.DemandeEnrichie e) {
        DemandeRecolte demande = e.demande();
        return new DemandeRecolteReponse(demande.getId(), demande.getDateDemande(), demande.getDateSouhaitee(),
                demande.getQuantiteEstimee(), demande.getTypeRecolte(), demande.getStatutRecolte(), demande.getCommentaire(),
                demande.getVergerId(), demande.getAgriculteurId(), demande.getResponsableCollecteId(), demande.getTourneeId(),
                e.vergerNom(), e.agriculteurNom(), e.indiceMaturite());
    }
}
