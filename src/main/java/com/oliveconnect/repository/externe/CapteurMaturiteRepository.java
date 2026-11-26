package com.oliveconnect.repository.externe;

import com.oliveconnect.entity.externe.CapteurMaturite;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;

public interface CapteurMaturiteRepository extends MongoRepository<CapteurMaturite, String> {

    /** localisation is a text label (e.g. "Verger Nord"), not coordinates -- see step 6. */
    List<CapteurMaturite> findByLocalisation(String localisation);
}
