package com.oliveconnect.repository.externe;

import com.oliveconnect.entity.externe.SystemePressoir;
import org.springframework.data.mongodb.repository.MongoRepository;

/**
 * No extra query methods: SystemePressoir is always looked up by id, via
 * Reception.systemePressoirId / Pesee.sourceSystemeId -- there's no use case
 * yet for searching it by its only own field (adresse). Kept anyway so a
 * future import Service depends on a correctly typed repository instead of
 * filtering SourceExterneRepository results by hand.
 */
public interface SystemePressoirRepository extends MongoRepository<SystemePressoir, String> {
}
