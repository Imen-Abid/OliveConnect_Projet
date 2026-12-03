package com.oliveconnect.repository.planification;

import com.oliveconnect.entity.planification.Benne;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;

public interface BenneRepository extends MongoRepository<Benne, String> {

    /** e.g. "find a benne big enough for this estimated harvest quantity" when affecting resources to a tournee. */
    List<Benne> findByCapaciteGreaterThanEqual(Double capacite);
}
