package com.oliveconnect.controller.planification;

import com.oliveconnect.entity.utilisateurs.ChefEquipe;
import com.oliveconnect.entity.utilisateurs.Utilisateur;

/** RC10: a chef d'équipe the RC can give a tournée to (no contact details: not needed to choose). */
public record ChefEquipeReponse(String id, String nom, String prenom, String matricule) {

    public static ChefEquipeReponse depuis(Utilisateur utilisateur) {
        String matricule = utilisateur instanceof ChefEquipe chef ? chef.getMatricule() : null;
        return new ChefEquipeReponse(utilisateur.getId(), utilisateur.getNom(), utilisateur.getPrenom(), matricule);
    }
}
