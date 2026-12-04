package com.oliveconnect.controller.utilisateurs;

import com.oliveconnect.entity.utilisateurs.Role;
import com.oliveconnect.entity.utilisateurs.Utilisateur;
import com.oliveconnect.exception.RessourceIntrouvableException;
import com.oliveconnect.repository.utilisateurs.RoleRepository;
import com.oliveconnect.security.UtilisateurAuthentifie;
import com.oliveconnect.service.utilisateurs.UtilisateurService;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;
import java.util.stream.Collectors;

/**
 * "/moi" is open to any authenticated profile (the JWT's own userId claim is
 * the only identity it trusts, see UtilisateurAuthentifie); account
 * activation/deactivation stays Administrateur-only, same as CompteController.
 */
@RestController
@RequestMapping("/api/utilisateurs")
public class UtilisateurController {

    private final UtilisateurService utilisateurService;
    private final RoleRepository roleRepository;

    public UtilisateurController(UtilisateurService utilisateurService, RoleRepository roleRepository) {
        this.utilisateurService = utilisateurService;
        this.roleRepository = roleRepository;
    }

    /** AD02: every account (all six profiles), newest first. ?recherche= filters on email, nom or prénom. */
    @GetMapping
    @PreAuthorize("hasRole('ADMINISTRATEUR')")
    public PageComptesReponse lister(@RequestParam(defaultValue = "0") int page,
                                     @RequestParam(defaultValue = "20") int taille,
                                     @RequestParam(required = false) String recherche) {
        Page<Utilisateur> resultat = utilisateurService.lister(page, taille, recherche);
        // 6 roles: one query for all of them instead of one per account.
        Map<String, String> nomsDesRoles = roleRepository.findAll().stream()
                .collect(Collectors.toMap(Role::getId, Role::getNom));
        return new PageComptesReponse(
                resultat.getContent().stream()
                        .map(u -> CompteReponse.depuis(u, nomsDesRoles.getOrDefault(u.getRoleId(), "")))
                        .toList(),
                resultat.getNumber(), resultat.getSize(), resultat.getTotalElements(), resultat.getTotalPages());
    }

    @GetMapping("/moi")
    public CompteReponse monProfil(@AuthenticationPrincipal UtilisateurAuthentifie principal) {
        Utilisateur utilisateur = utilisateurService.trouverParId(principal.id());
        return CompteReponse.depuis(utilisateur, nomDuRole(utilisateur));
    }

    @PutMapping("/moi")
    public CompteReponse modifierMonProfil(@AuthenticationPrincipal UtilisateurAuthentifie principal,
                                            @Valid @RequestBody ModifierProfilRequest requete) {
        Utilisateur utilisateur = utilisateurService.modifierInformationsPersonnelles(
                principal.id(), requete.nom(), requete.prenom(), requete.telephone());
        return CompteReponse.depuis(utilisateur, nomDuRole(utilisateur));
    }

    @PutMapping("/{id}/activer")
    @PreAuthorize("hasRole('ADMINISTRATEUR')")
    public CompteReponse activer(@PathVariable String id) {
        Utilisateur utilisateur = utilisateurService.activerCompte(id);
        return CompteReponse.depuis(utilisateur, nomDuRole(utilisateur));
    }

    @PutMapping("/{id}/desactiver")
    @PreAuthorize("hasRole('ADMINISTRATEUR')")
    public CompteReponse desactiver(@PathVariable String id) {
        Utilisateur utilisateur = utilisateurService.desactiverCompte(id);
        return CompteReponse.depuis(utilisateur, nomDuRole(utilisateur));
    }

    private String nomDuRole(Utilisateur utilisateur) {
        Role role = roleRepository.findById(utilisateur.getRoleId())
                .orElseThrow(() -> new RessourceIntrouvableException("Rôle introuvable pour cet utilisateur."));
        return role.getNom();
    }
}
