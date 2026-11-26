package com.oliveconnect.service.utilisateurs;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

/**
 * Inserts the six fixed roles on startup if they don't already exist yet.
 * Safe to run on every boot (creerSiAbsent is idempotent) -- this is what
 * guarantees RoleService.trouverParNom("AGRICULTEUR") etc. never fails with
 * "role not found" just because nobody seeded the database first.
 */
@Component
public class RoleSeeder implements ApplicationRunner {

    private final RoleService roleService;

    public RoleSeeder(RoleService roleService) {
        this.roleService = roleService;
    }

    @Override
    public void run(ApplicationArguments args) {
        roleService.creerSiAbsent("AGRICULTEUR", "Gestion des vergers et des demandes de récolte");
        roleService.creerSiAbsent("RESPONSABLE_COLLECTE", "Validation, planification et coordination des collectes");
        roleService.creerSiAbsent("CHEF_EQUIPE", "Supervision et suivi des tournées sur le terrain");
        roleService.creerSiAbsent("RESPONSABLE_LOGISTIQUE", "Gestion des ressources et des affectations");
        roleService.creerSiAbsent("RESPONSABLE_PRESSOIR", "Réception, pesée et qualité au pressoir");
        roleService.creerSiAbsent("ADMINISTRATEUR", "Gestion des comptes, des rôles et du système");
    }
}
