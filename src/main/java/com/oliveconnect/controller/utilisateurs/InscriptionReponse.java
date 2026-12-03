package com.oliveconnect.controller.utilisateurs;

import com.oliveconnect.entity.enums.StatutDemandeInscription;
import com.oliveconnect.entity.utilisateurs.DemandeInscription;

import java.time.LocalDateTime;

/** Deliberately excludes motDePasse (hashed or not, a demande's password hash has no reason to ever leave the server). */
public record InscriptionReponse(
        String id, String nom, String prenom, String email, String telephone, String adresse,
        String commentaire, StatutDemandeInscription statut, LocalDateTime dateDemande, String administrateurId) {

    public static InscriptionReponse depuis(DemandeInscription demande) {
        return new InscriptionReponse(demande.getId(), demande.getNom(), demande.getPrenom(), demande.getEmail(),
                demande.getTelephone(), demande.getAdresse(), demande.getCommentaire(), demande.getStatut(),
                demande.getDateDemande(), demande.getAdministrateurId());
    }
}
