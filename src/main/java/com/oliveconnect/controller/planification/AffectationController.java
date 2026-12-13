package com.oliveconnect.controller.planification;

import com.oliveconnect.service.planification.AffectationService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** RC12/RL08-RL10 "affecter les ressources" -- reserving/freeing stays RESPONSABLE_LOGISTIQUE-only; reading who's assigned to what is shared with the roles that need to know. */
@RestController
@RequestMapping("/api/affectations")
public class AffectationController {

    private final AffectationService affectationService;

    public AffectationController(AffectationService affectationService) {
        this.affectationService = affectationService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('RESPONSABLE_LOGISTIQUE')")
    public AffectationReponse affecter(@Valid @RequestBody AffecterRequest requete) {
        return AffectationReponse.depuis(affectationService.affecter(
                requete.tourneeId(), requete.ressourceId(), requete.dateAffectation(), requete.quantite()));
    }

    /** RL08-RL10 from the calendar: several resources for one tournée, all or nothing. */
    @PostMapping("/lot")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('RESPONSABLE_LOGISTIQUE')")
    public List<AffectationReponse> affecterPlusieurs(@Valid @RequestBody AffecterLotRequest requete) {
        return affectationService.affecterPlusieurs(requete.tourneeId(), requete.ressourceIds()).stream()
                .map(AffectationReponse::depuis).toList();
    }

    @PostMapping("/{id}/liberer")
    @PreAuthorize("hasRole('RESPONSABLE_LOGISTIQUE')")
    public AffectationReponse liberer(@PathVariable String id) {
        return AffectationReponse.depuis(affectationService.liberer(id));
    }

    @GetMapping("/tournee/{tourneeId}")
    @PreAuthorize("hasAnyRole('CHEF_EQUIPE', 'RESPONSABLE_COLLECTE', 'RESPONSABLE_LOGISTIQUE')")
    public List<AffectationReponse> listerPourTournee(@PathVariable String tourneeId) {
        return affectationService.listerPourTournee(tourneeId).stream().map(AffectationReponse::depuis).toList();
    }

    @GetMapping("/ressource/{ressourceId}")
    @PreAuthorize("hasRole('RESPONSABLE_LOGISTIQUE')")
    public List<AffectationReponse> listerPourRessource(@PathVariable String ressourceId) {
        return affectationService.listerPourRessource(ressourceId).stream().map(AffectationReponse::depuis).toList();
    }
}
