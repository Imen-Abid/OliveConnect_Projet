package com.oliveconnect.repository.planification;

import com.oliveconnect.entity.planification.Ouvrier;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;

public interface OuvrierRepository extends MongoRepository<Ouvrier, String> {

    List<Ouvrier> findByDisponibilite(Boolean disponibilite);

    List<Ouvrier> findByRole(String role);
}
