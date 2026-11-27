package com.oliveconnect.repository.externe;

import com.oliveconnect.entity.enums.StatutService;
import com.oliveconnect.entity.externe.ServiceMeteo;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;
import java.util.Optional;

public interface ServiceMeteoRepository extends MongoRepository<ServiceMeteo, String> {

    /** Backs AD08 "Superviser le serveur" -- which weather sources are ACTIF/INACTIF/ERREUR. */
    List<ServiceMeteo> findByStatut(StatutService statut);

    /** Added in step 16: seeding (idempotency check) and import resolution both need this by name. */
    Optional<ServiceMeteo> findByNom(String nom);
}
