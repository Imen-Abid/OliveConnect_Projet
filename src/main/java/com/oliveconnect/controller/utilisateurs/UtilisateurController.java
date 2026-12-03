package com.oliveconnect.controller.utilisateurs;

import com.oliveconnect.entity.utilisateurs.Role;
import com.oliveconnect.entity.utilisateurs.Utilisateur;
import com.oliveconnect.exception.RessourceIntrouvableException;
import com.oliveconnect.repository.utilisateurs.RoleRepository;
import com.oliveconnect.security.UtilisateurAuthentifie;
import com.oliveconnect.service.utilisateurs.UtilisateurService;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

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
