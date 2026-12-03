package com.oliveconnect.repository.utilisateurs;

import com.oliveconnect.entity.utilisateurs.Role;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.Optional;

/** Roles are seeded once (the 6 fixed profiles) and looked up by name, not by raw id. */
public interface RoleRepository extends MongoRepository<Role, String> {

    Optional<Role> findByNom(String nom);
}
