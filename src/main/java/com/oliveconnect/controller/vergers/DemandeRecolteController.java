package com.oliveconnect.controller.vergers;

import com.oliveconnect.entity.vergers.DemandeRecolte;
import com.oliveconnect.security.UtilisateurAuthentifie;
import com.oliveconnect.service.vergers.DemandeRecolteService;
import com.oliveconnect.service.vergers.PrioriteService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Agriculteur self-service (A05/A10) vs. ResponsableCollecte review (RC02/
 * RC04/RC05) -- two distinct @PreAuthorize roles on the same resource,
 * ownership enforced further down in DemandeRecolteService for the
 * Agriculteur-facing operations (an id alone isn't enough to prove whose
 * demande it is, see exigerProprietaire there).
 */
@RestController
@RequestMapping("/api/demandes-recolte")
public class DemandeRecolteController {

    private final DemandeRecolteService demandeRecolteService;
    private final PrioriteService prioriteService;

    public DemandeRecolteController(DemandeRecolteService demandeRecolteService, PrioriteService prioriteService) {
        this.demandeRecolteService = demandeRecolteService;
        this.prioriteService = prioriteService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('AGRICULTEUR')")
    public DemandeRecolteReponse declarer(@AuthenticationPrincipal UtilisateurAuthentifie agriculteur,
                                           @Valid @RequestBody DeclarerRecolteRequest requete) {
        DemandeRecolte demande = demandeRecolteService.declarerRecolte(agriculteur.id(), requete.vergerId(),
                requete.dateSouhaitee(), requete.quantiteEstimee(), requete.typeRecolte(), requete.commentaire());
        return DemandeRecolteReponse.depuis(demande);
    }

    @GetMapping("/moi")
    @PreAuthorize("hasRole('AGRICULTEUR')")
    public List<DemandeRecolteReponse> mesDemandes(@AuthenticationPrincipal UtilisateurAuthentifie agriculteur) {
        return demandeRecolteService.listerMesDemandes(agriculteur.id()).stream().map(DemandeRecolteReponse::depuis).toList();
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('AGRICULTEUR')")
    public DemandeRecolteReponse modifier(@AuthenticationPrincipal UtilisateurAuthentifie agriculteur,
                                           @PathVariable String id, @Valid @RequestBody ModifierDemandeRequest requete) {
        DemandeRecolte demande = demandeRecolteService.modifierDemande(id, agriculteur.id(),
                requete.dateSouhaitee(), requete.quantiteEstimee(), requete.commentaire());
        return DemandeRecolteReponse.depuis(demande);
    }

    @PostMapping("/{id}/annuler")
    @PreAuthorize("hasRole('AGRICULTEUR')")
    public DemandeRecolteReponse annuler(@AuthenticationPrincipal UtilisateurAuthentifie agriculteur, @PathVariable String id) {
        DemandeRecolte demande = demandeRecolteService.annulerDemande(id, agriculteur.id());
        return DemandeRecolteReponse.depuis(demande);
    }

    @GetMapping("/en-attente")
    @PreAuthorize("hasRole('RESPONSABLE_COLLECTE')")
    public List<DemandeRecolteReponse> listerEnAttente() {
        // RC08: in priority order -- urgent first, then the ripest verger, then the earliest wished date.
        return prioriteService.enrichirEtTrier(demandeRecolteService.listerEnAttente()).stream()
                .map(DemandeRecolteReponse::depuis).toList();
    }

    /** RC10: validated demandes not yet in a tournée, same priority order, to build tournées from. */
    @GetMapping("/a-planifier")
    @PreAuthorize("hasRole('RESPONSABLE_COLLECTE')")
    public List<DemandeRecolteReponse> listerAPlanifier() {
        return prioriteService.enrichirEtTrier(demandeRecolteService.listerAPlanifier()).stream()
                .map(DemandeRecolteReponse::depuis).toList();
    }

    @PostMapping("/{id}/valider")
    @PreAuthorize("hasRole('RESPONSABLE_COLLECTE')")
    public DemandeRecolteReponse valider(@AuthenticationPrincipal UtilisateurAuthentifie responsable, @PathVariable String id) {
        DemandeRecolte demande = demandeRecolteService.valider(id, responsable.id());
        return DemandeRecolteReponse.depuis(demande);
    }

    @PostMapping("/{id}/refuser")
    @PreAuthorize("hasRole('RESPONSABLE_COLLECTE')")
    public DemandeRecolteReponse refuser(@AuthenticationPrincipal UtilisateurAuthentifie responsable, @PathVariable String id) {
        DemandeRecolte demande = demandeRecolteService.refuser(id, responsable.id());
        return DemandeRecolteReponse.depuis(demande);
    }
}
