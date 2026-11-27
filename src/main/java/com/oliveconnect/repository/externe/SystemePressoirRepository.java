package com.oliveconnect.repository.externe;

import com.oliveconnect.entity.externe.SystemePressoir;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.Optional;

/**
 * Step 11 left this with no extra query methods: SystemePressoir was always
 * looked up by id, via Reception.systemePressoirId / Pesee.sourceSystemeId,
 * and nothing needed to search it by its own field (adresse). Step 16 is
 * the first real need -- seeding it idempotently requires a lookup by name.
 */
public interface SystemePressoirRepository extends MongoRepository<SystemePressoir, String> {

    Optional<SystemePressoir> findByNom(String nom);
}
