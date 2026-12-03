package com.oliveconnect.repository.utilisateurs;

import com.oliveconnect.entity.utilisateurs.ChefEquipe;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.Optional;

public interface ChefEquipeRepository extends MongoRepository<ChefEquipe, String> {

    Optional<ChefEquipe> findByMatricule(String matricule);
}
