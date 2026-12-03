package com.oliveconnect.controller.auth;

import com.oliveconnect.entity.utilisateurs.Role;
import com.oliveconnect.entity.utilisateurs.Utilisateur;
import com.oliveconnect.exception.RessourceIntrouvableException;
import com.oliveconnect.repository.utilisateurs.RoleRepository;
import com.oliveconnect.security.JwtService;
import com.oliveconnect.service.utilisateurs.UtilisateurService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * The one controller this step builds -- issuing a token is the minimum
 * needed to demonstrate and test JWT auth at all. Every other endpoint
 * (one controller per Service built across steps 12-16, plus /register for
 * DemandeInscriptionService) is still a separate future step; this isn't
 * the start of the full Controller layer, just its unavoidable prerequisite.
 */
@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final UtilisateurService utilisateurService;
    private final RoleRepository roleRepository;
    private final JwtService jwtService;

    public AuthController(UtilisateurService utilisateurService, RoleRepository roleRepository, JwtService jwtService) {
        this.utilisateurService = utilisateurService;
        this.roleRepository = roleRepository;
        this.jwtService = jwtService;
    }

    @PostMapping("/login")
    public ConnexionReponse seConnecter(@Valid @RequestBody ConnexionDemande demande) {
        Utilisateur utilisateur = utilisateurService.verifierIdentifiants(demande.email(), demande.motDePasse())
                .orElseThrow(IdentifiantsInvalidesException::new);
        Role role = roleRepository.findById(utilisateur.getRoleId())
                .orElseThrow(() -> new RessourceIntrouvableException("Rôle introuvable pour cet utilisateur."));

        String token = jwtService.genererToken(utilisateur.getId(), utilisateur.getEmail(), role.getNom());
        return new ConnexionReponse(token, utilisateur.getId(), utilisateur.getNom(), utilisateur.getPrenom(), role.getNom());
    }
}
