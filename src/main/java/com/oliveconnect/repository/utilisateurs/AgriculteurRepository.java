package com.oliveconnect.repository.utilisateurs;

import com.oliveconnect.entity.utilisateurs.Agriculteur;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.Optional;

/**
 * Scoped to Agriculteur only, even though it shares the "utilisateurs"
 * collection with five other profiles: Spring Data adds a type-restricting
 * filter (on _class) to every method here automatically, so findAll(),
 * count(), etc. only ever see Agriculteur documents.
 */
public interface AgriculteurRepository extends MongoRepository<Agriculteur, String> {

    Optional<Agriculteur> findByNumeroAdherent(String numeroAdherent);
}
