package com.oliveconnect.controller.pressoirs;

import com.oliveconnect.entity.enums.StatutPressoir;
import com.oliveconnect.entity.pressoirs.Pressoir;
import com.oliveconnect.exception.RessourceIntrouvableException;
import com.oliveconnect.security.UtilisateurAuthentifie;
import com.oliveconnect.service.pressoirs.PressoirService;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.oliveconnect.service.pressoirs.CapacitePressoirService;

import java.time.LocalDate;
import java.util.List;

/**
 * AD05 "gérer les référentiels" (ADMINISTRATEUR creates pressoirs) vs. RP01/
 * RP08/RP09 (the assigned ResponsablePressoir running their own); RC checking
 * which pressoirs have capacity is RESPONSABLE_COLLECTE's own read, same
 * split used throughout steps 18-20.
 */
@RestController
@RequestMapping("/api/pressoirs")
public class PressoirController {

    private final PressoirService pressoirService;
    private final CapacitePressoirService capacitePressoirService;

    public PressoirController(PressoirService pressoirService, CapacitePressoirService capacitePressoirService) {
        this.pressoirService = pressoirService;
        this.capacitePressoirService = capacitePressoirService;
    }

    /** RP08 for the responsable collecte: every pressoir and what it can still take on that day (default today). */
    @GetMapping("/capacites")
    @PreAuthorize("hasAnyRole('RESPONSABLE_COLLECTE', 'RESPONSABLE_PRESSOIR', 'ADMINISTRATEUR')")
    public List<CapacitePressoirReponse> capacites(@RequestParam(required = false) LocalDate date) {
        return capacitePressoirService.capacitesAu(date != null ? date : LocalDate.now()).stream()
                .map(CapacitePressoirReponse::depuis).toList();
    }

    /** RP08 for the pressoir itself: its load day by day (default: 7 days from today). */
    @GetMapping("/moi/previsions")
    @PreAuthorize("hasRole('RESPONSABLE_PRESSOIR')")
    public List<CapaciteJourReponse> mesPrevisions(@AuthenticationPrincipal UtilisateurAuthentifie responsable,
                                                   @RequestParam(required = false) LocalDate debut,
                                                   @RequestParam(defaultValue = "7") int jours) {
        Pressoir pressoir = pressoirService.trouverParResponsable(responsable.id())
                .orElseThrow(() -> new RessourceIntrouvableException("Aucun pressoir associé à ce responsable."));
        return capacitePressoirService.previsions(pressoir, debut != null ? debut : LocalDate.now(), jours).stream()
                .map(CapaciteJourReponse::depuis).toList();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('ADMINISTRATEUR')")
    public PressoirReponse creer(@Valid @RequestBody CreerPressoirRequest requete) {
        Pressoir pressoir = pressoirService.creerPressoir(requete.nom(), requete.location(), requete.adresse(),
                requete.capaciteTotale(), requete.responsableId());
        return PressoirReponse.depuis(pressoir);
    }

    @GetMapping("/moi")
    @PreAuthorize("hasRole('RESPONSABLE_PRESSOIR')")
    public PressoirReponse monPressoir(@AuthenticationPrincipal UtilisateurAuthentifie responsable) {
        Pressoir pressoir = pressoirService.trouverParResponsable(responsable.id())
                .orElseThrow(() -> new RessourceIntrouvableException("Aucun pressoir associé à ce responsable."));
        return PressoirReponse.depuis(pressoir);
    }

    @GetMapping
    @PreAuthorize("hasRole('RESPONSABLE_COLLECTE')")
    public List<PressoirReponse> listerParStatut(@RequestParam StatutPressoir statut) {
        return pressoirService.listerParStatut(statut).stream().map(PressoirReponse::depuis).toList();
    }

    @PutMapping("/{id}/capacite")
    @PreAuthorize("hasRole('RESPONSABLE_PRESSOIR')")
    public PressoirReponse actualiserCapacite(@AuthenticationPrincipal UtilisateurAuthentifie responsable,
                                               @PathVariable String id, @Valid @RequestBody ActualiserCapaciteRequest requete) {
        Pressoir pressoir = pressoirService.actualiserCapacite(id, responsable.id(), requete.nouvelleCapaciteTotale(), requete.nouveauStatut(),
                requete.commentaire());
        return PressoirReponse.depuis(pressoir);
    }
}
