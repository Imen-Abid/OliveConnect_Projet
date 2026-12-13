package com.oliveconnect.repository.externe;

import com.oliveconnect.entity.externe.SystemePressoir;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.data.mongodb.repository.Query;

import java.util.List;
import java.util.Optional;

/**
 * Step 11 left this with no extra query methods: SystemePressoir was always
 * looked up by id, via Reception.systemePressoirId / Pesee.sourceSystemeId,
 * and nothing needed to search it by its own field (adresse). Step 16 is
 * the first real need -- seeding it idempotently requires a lookup by name.
 *
 * Queries are restricted to type 'SYSTEME_PRESSOIR': the "sources_externes"
 * collection is shared with the other source kinds and Spring Data does NOT
 * narrow a sub-type repository to its own documents. Use
 * findAllSystemesPressoir(), not findAll(), to list them.
 */
public interface SystemePressoirRepository extends MongoRepository<SystemePressoir, String> {

    @Query("{ 'type': 'SYSTEME_PRESSOIR' }")
    List<SystemePressoir> findAllSystemesPressoir();

    @Query("{ 'type': 'SYSTEME_PRESSOIR', 'nom': ?0 }")
    Optional<SystemePressoir> findByNom(String nom);
}
