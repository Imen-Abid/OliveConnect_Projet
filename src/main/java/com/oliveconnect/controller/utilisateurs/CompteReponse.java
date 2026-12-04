package com.oliveconnect.controller.utilisateurs;

import com.oliveconnect.entity.utilisateurs.Agriculteur;
import com.oliveconnect.entity.utilisateurs.ChefEquipe;
import com.oliveconnect.entity.utilisateurs.Utilisateur;

import java.time.LocalDateTime;

/**
 * The one safe shape every "/comptes" and "/utilisateurs" endpoint returns,
 * regardless of which of the six concrete Utilisateur subtypes it wraps --
 * deliberately excludes motDePasse, which the entity still carries as its
 * BCrypt hash. numeroAdherent/matricule are null unless the account is
 * actually an Agriculteur/ChefEquipe; a generic Map here would dodge that
 * typing for no real benefit, since there are only two subtype-specific
 * fields in the whole hierarchy (see Agriculteur/ChefEquipe).
 */
public record CompteReponse(
        String id, String nom, String prenom, String email, String telephone,
        Boolean actif, String role, LocalDateTime dateCreation,
        String numeroAdherent, String matricule,
        /** True while the account waits for its owner to open the invitation link and choose a password. */
        boolean invitationEnAttente) {

    public static CompteReponse depuis(Utilisateur utilisateur, String roleNom) {
        String numeroAdherent = utilisateur instanceof Agriculteur a ? a.getNumeroAdherent() : null;
        String matricule = utilisateur instanceof ChefEquipe c ? c.getMatricule() : null;
        return new CompteReponse(utilisateur.getId(), utilisateur.getNom(), utilisateur.getPrenom(),
                utilisateur.getEmail(), utilisateur.getTelephone(), utilisateur.getActif(), roleNom,
                utilisateur.getDateCreation(), numeroAdherent, matricule, utilisateur.getMotDePasse() == null);
    }
}
