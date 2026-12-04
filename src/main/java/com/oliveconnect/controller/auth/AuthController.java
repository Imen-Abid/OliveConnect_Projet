package com.oliveconnect.controller.auth;

import com.oliveconnect.entity.utilisateurs.Role;
import com.oliveconnect.entity.utilisateurs.Utilisateur;
import com.oliveconnect.exception.RessourceIntrouvableException;
import com.oliveconnect.repository.utilisateurs.RoleRepository;
import com.oliveconnect.security.JwtService;
import com.oliveconnect.security.LimiteurTentativesConnexion;
import com.oliveconnect.service.utilisateurs.CompteService;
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
    private final CompteService compteService;
    private final LimiteurTentativesConnexion limiteur;

    public AuthController(UtilisateurService utilisateurService, RoleRepository roleRepository, JwtService jwtService,
                          CompteService compteService, LimiteurTentativesConnexion limiteur) {
        this.utilisateurService = utilisateurService;
        this.roleRepository = roleRepository;
        this.jwtService = jwtService;
        this.compteService = compteService;
        this.limiteur = limiteur;
    }

    /**
     * Public (under /api/auth/**): an account created by an Administrateur is
     * activated by the person themselves, with the token from the invitation
     * email and the password they choose. Logs them straight in, so the
     * response is the same as /login's.
     */
    @PostMapping("/activer-compte")
    public ConnexionReponse activerCompte(@Valid @RequestBody ActivationCompteRequest demande) {
        Utilisateur utilisateur = compteService.activerParInvitation(demande.token(), demande.motDePasse());
        return reponseConnexion(utilisateur);
    }

    @PostMapping("/login")
    public ConnexionReponse seConnecter(@Valid @RequestBody ConnexionDemande demande) {
        // Checked before the password: while blocked, even the right password is refused (429).
        limiteur.verifierNonBloque(demande.email());
        Utilisateur utilisateur = utilisateurService.verifierIdentifiants(demande.email(), demande.motDePasse())
                .orElse(null);
        if (utilisateur == null) {
            limiteur.enregistrerEchec(demande.email());
            throw new IdentifiantsInvalidesException();
        }
        limiteur.enregistrerSucces(demande.email());
        return reponseConnexion(utilisateur);
    }

    private ConnexionReponse reponseConnexion(Utilisateur utilisateur) {
        Role role = roleRepository.findById(utilisateur.getRoleId())
                .orElseThrow(() -> new RessourceIntrouvableException("Rôle introuvable pour cet utilisateur."));

        String token = jwtService.genererToken(utilisateur.getId(), utilisateur.getEmail(), role.getNom());
        return new ConnexionReponse(token, utilisateur.getId(), utilisateur.getNom(), utilisateur.getPrenom(), role.getNom());
    }
}
