package com.oliveconnect.repository.externe;

import com.oliveconnect.entity.externe.CapteurMaturite;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.data.mongodb.repository.Query;

import java.util.List;
import java.util.Optional;

/**
 * Every query here is restricted to type 'CAPTEUR_MATURITE': the
 * "sources_externes" collection is shared with the other source kinds, and
 * Spring Data does NOT narrow a sub-type repository to its own documents
 * (inherited findAll() returns every source). Use findAllCapteurs(), not
 * findAll(), to list capteurs.
 */
public interface CapteurMaturiteRepository extends MongoRepository<CapteurMaturite, String> {

    @Query("{ 'type': 'CAPTEUR_MATURITE' }")
    List<CapteurMaturite> findAllCapteurs();

    /** localisation is a text label (e.g. "Verger Nord"), not coordinates -- see step 6. */
    @Query("{ 'type': 'CAPTEUR_MATURITE', 'localisation': ?0 }")
    List<CapteurMaturite> findByLocalisation(String localisation);

    /** Added in step 16: seeding (idempotency check) and import resolution both need this by name. */
    @Query("{ 'type': 'CAPTEUR_MATURITE', 'nom': ?0 }")
    Optional<CapteurMaturite> findByNom(String nom);
}
