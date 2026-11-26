package com.oliveconnect.repository.externe;

import com.oliveconnect.entity.externe.SourceExterne;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;
import java.util.Optional;

/**
 * Base repository over the abstract SourceExterne type -- used for the
 * cross-cutting admin view (AD05/AD08: "gérer les référentiels", "superviser
 * le serveur") that lists every external source regardless of which concrete
 * kind it is, same role UtilisateurRepository/RessourceRepository play for
 * their own hierarchies.
 */
public interface SourceExterneRepository extends MongoRepository<SourceExterne, String> {

    List<SourceExterne> findByType(String type);

    Optional<SourceExterne> findByNom(String nom);
}
