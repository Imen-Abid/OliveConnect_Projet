package com.oliveconnect.repository.planification;

import com.oliveconnect.entity.enums.StatutRessource;
import com.oliveconnect.entity.enums.TypeRessource;
import com.oliveconnect.entity.planification.Ressource;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;

/**
 * Base repository over the abstract Ressource type -- used for the one
 * genuinely cross-cutting query: "what's available", regardless of whether
 * it's an Ouvrier or a piece of material. Backs RC11/RL07 "Consulter la
 * disponibilité des ressources", same role UtilisateurRepository plays for
 * login in the Utilisateur hierarchy.
 */
public interface RessourceRepository extends MongoRepository<Ressource, String> {

    List<Ressource> findByStatutRessource(StatutRessource statutRessource);

    List<Ressource> findByTypeRessource(TypeRessource typeRessource);
}
