package com.oliveconnect.repository.utilisateurs;

import com.oliveconnect.entity.utilisateurs.Administrateur;
import org.springframework.data.mongodb.repository.MongoRepository;

public interface AdministrateurRepository extends MongoRepository<Administrateur, String> {
}
