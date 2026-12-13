package com.oliveconnect.controller.planification;

import com.oliveconnect.entity.enums.StatutMateriel;
import com.oliveconnect.entity.enums.StatutRessource;
import com.oliveconnect.entity.enums.TypeMateriel;
import com.oliveconnect.entity.enums.TypeRessource;
import com.oliveconnect.entity.planification.Benne;
import com.oliveconnect.entity.planification.Equipement;
import com.oliveconnect.entity.planification.Ouvrier;
import com.oliveconnect.entity.planification.Ressource;
import com.oliveconnect.entity.planification.RessourceMaterielle;
import com.oliveconnect.entity.planification.Tracteur;

/**
 * Same reasoning as step 18's CompteReponse: one safe shape for every
 * concrete Ressource subtype (Ouvrier/Tracteur/Benne/Equipement), with the
 * subtype-specific fields left null when they don't apply rather than one
 * DTO per creerXxx endpoint.
 */
public record RessourceReponse(
        String id, String reference, TypeRessource typeRessource, StatutRessource statutRessource,
        String nom, String prenom, String role, Boolean disponibilite,
        TypeMateriel typeMateriel, StatutMateriel statutMateriel,
        String immatriculation, Double capacite, String type,
        String description, String motifIndisponibilite) {

    public static RessourceReponse depuis(Ressource ressource) {
        String nom = ressource instanceof Ouvrier o ? o.getNom() : null;
        String prenom = ressource instanceof Ouvrier o ? o.getPrenom() : null;
        String role = ressource instanceof Ouvrier o ? o.getRole() : null;
        Boolean disponibilite = ressource instanceof Ouvrier o ? o.getDisponibilite() : null;
        TypeMateriel typeMateriel = ressource instanceof RessourceMaterielle m ? m.getTypeMateriel() : null;
        StatutMateriel statutMateriel = ressource instanceof RessourceMaterielle m ? m.getStatutMateriel() : null;
        String immatriculation = ressource instanceof Tracteur t ? t.getImmatriculation() : null;
        Double capacite = ressource instanceof Benne b ? b.getCapacite() : null;
        String type = ressource instanceof Equipement e ? e.getType() : null;

        return new RessourceReponse(ressource.getId(), ressource.getReference(), ressource.getTypeRessource(),
                ressource.getStatutRessource(), nom, prenom, role, disponibilite, typeMateriel, statutMateriel,
                immatriculation, capacite, type, ressource.getDescription(), ressource.getMotifIndisponibilite());
    }
}
