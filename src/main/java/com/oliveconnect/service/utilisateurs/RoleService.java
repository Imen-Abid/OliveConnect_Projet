package com.oliveconnect.service.utilisateurs;

import com.oliveconnect.entity.utilisateurs.Role;
import com.oliveconnect.repository.utilisateurs.RoleRepository;
import org.springframework.stereotype.Service;

import java.util.Optional;

@Service
public class RoleService {

    private final RoleRepository roleRepository;

    public RoleService(RoleRepository roleRepository) {
        this.roleRepository = roleRepository;
    }

    public Optional<Role> trouverParNom(String nom) {
        return roleRepository.findByNom(nom);
    }

    /** "CHEF_EQUIPE", "AGRICULTEUR"... for a Utilisateur.roleId. */
    public String nomDuRole(String roleId) {
        return roleId == null ? "" : roleRepository.findById(roleId).map(Role::getNom).orElse("");
    }

    /** Idempotent: returns the existing role if one already has this name, otherwise creates it. Used by RoleSeeder at startup. */
    public Role creerSiAbsent(String nom, String description) {
        return roleRepository.findByNom(nom).orElseGet(() -> {
            Role role = new Role();
            role.setNom(nom);
            role.setDescription(description);
            return roleRepository.save(role);
        });
    }
}
