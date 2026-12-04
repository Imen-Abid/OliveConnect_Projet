package com.oliveconnect.controller.utilisateurs;

import com.oliveconnect.entity.utilisateurs.Agriculteur;
import com.oliveconnect.entity.utilisateurs.DemandeInscription;
import com.oliveconnect.repository.utilisateurs.RoleRepository;
import com.oliveconnect.security.UtilisateurAuthentifie;
import com.oliveconnect.service.utilisateurs.DemandeInscriptionService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * V05/A01 "demander une inscription" (public, a Visitor with no account yet)
 * + its AD-side review queue and decision. soumettre(), verifierEmail() and
 * renvoyerCode() are listed as permitAll in SecurityConfig alongside
 * /api/auth/** -- everything else here stays behind the default
 * authenticated+@PreAuthorize wall.
 */
@RestController
@RequestMapping("/api/inscriptions")
public class InscriptionController {

    private final DemandeInscriptionService demandeInscriptionService;
    private final RoleRepository roleRepository;

    public InscriptionController(DemandeInscriptionService demandeInscriptionService, RoleRepository roleRepository) {
        this.demandeInscriptionService = demandeInscriptionService;
        this.roleRepository = roleRepository;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public InscriptionReponse soumettre(@Valid @RequestBody InscriptionDemandeRequest requete) {
        DemandeInscription demande = demandeInscriptionService.soumettre(requete.nom(), requete.prenom(),
                requete.email(), requete.telephone(), requete.motDePasse(), requete.adresse(), requete.commentaire());
        return InscriptionReponse.depuis(demande);
    }

    /** Public: the applicant types the 6-digit code from the email. Moves the demande to EN_ATTENTE (the admin's queue). */
    @PostMapping("/verifier-email")
    public InscriptionReponse verifierEmail(@Valid @RequestBody VerificationEmailRequest requete) {
        return InscriptionReponse.depuis(demandeInscriptionService.verifierEmail(requete.email(), requete.code()));
    }

    /** Public: sends a new code (the previous one stops working). Limited to one per minute. */
    @PostMapping("/renvoyer-code")
    public InscriptionReponse renvoyerCode(@Valid @RequestBody RenvoiCodeRequest requete) {
        return InscriptionReponse.depuis(demandeInscriptionService.renvoyerCode(requete.email()));
    }

    @GetMapping("/en-attente")
    @PreAuthorize("hasRole('ADMINISTRATEUR')")
    public List<InscriptionReponse> listerEnAttente() {
        return demandeInscriptionService.listerEnAttente().stream().map(InscriptionReponse::depuis).toList();
    }

    @PostMapping("/{id}/accepter")
    @PreAuthorize("hasRole('ADMINISTRATEUR')")
    public CompteReponse accepter(@PathVariable String id, @AuthenticationPrincipal UtilisateurAuthentifie admin) {
        Agriculteur agriculteur = demandeInscriptionService.accepter(id, admin.id());
        String roleNom = roleRepository.findById(agriculteur.getRoleId()).map(r -> r.getNom()).orElse("AGRICULTEUR");
        return CompteReponse.depuis(agriculteur, roleNom);
    }

    @PostMapping("/{id}/refuser")
    @PreAuthorize("hasRole('ADMINISTRATEUR')")
    public InscriptionReponse refuser(@PathVariable String id, @AuthenticationPrincipal UtilisateurAuthentifie admin) {
        DemandeInscription demande = demandeInscriptionService.refuser(id, admin.id());
        return InscriptionReponse.depuis(demande);
    }
}
