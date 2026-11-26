package com.oliveconnect.repository.planification;

import com.oliveconnect.entity.planification.Tracteur;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.Optional;

public interface TracteurRepository extends MongoRepository<Tracteur, String> {

    Optional<Tracteur> findByImmatriculation(String immatriculation);
}
