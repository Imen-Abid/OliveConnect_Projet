package com.oliveconnect.repository.externe;

import com.oliveconnect.entity.enums.StatutService;
import com.oliveconnect.entity.externe.ServiceMeteo;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.data.mongodb.repository.Query;

import java.util.List;
import java.util.Optional;

/**
 * Every query here is restricted to type 'METEO': the "sources_externes"
 * collection also holds capteurs and systèmes pressoir, and Spring Data does
 * NOT narrow a sub-type repository to its own documents (inherited findAll()
 * returns every source, of every kind). Use findAllServicesMeteo(), not
 * findAll(), to list weather sources.
 */
public interface ServiceMeteoRepository extends MongoRepository<ServiceMeteo, String> {

    @Query("{ 'type': 'METEO' }")
    List<ServiceMeteo> findAllServicesMeteo();

    /** Backs AD08 "Superviser le serveur" -- which weather sources are ACTIF/INACTIF/ERREUR. */
    @Query("{ 'type': 'METEO', 'statut': ?0 }")
    List<ServiceMeteo> findByStatut(StatutService statut);

    /** Added in step 16: seeding (idempotency check) and import resolution both need this by name. */
    @Query("{ 'type': 'METEO', 'nom': ?0 }")
    Optional<ServiceMeteo> findByNom(String nom);
}
