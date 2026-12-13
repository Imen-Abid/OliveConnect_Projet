package com.oliveconnect.controller.planification;

import com.oliveconnect.security.UtilisateurAuthentifie;
import com.oliveconnect.service.planification.IncidentService;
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
 * CE09 "signaler un incident terrain" (ChefEquipe, ownership enforced in
 * IncidentService). resoudre() is opened to both CHEF_EQUIPE and
 * RESPONSABLE_LOGISTIQUE rather than restricted to one: IncidentService
 * itself has no addressee/ownership check on resoudre (see its class
 * comment -- the spec never names who's responsible for closing one), so
 * narrowing it to a single role here would invent a rule the service
 * doesn't actually enforce.
 */
@RestController
@RequestMapping("/api/incidents")
public class IncidentController {

    private final IncidentService incidentService;

    public IncidentController(IncidentService incidentService) {
        this.incidentService = incidentService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('CHEF_EQUIPE')")
    public IncidentReponse signaler(@AuthenticationPrincipal UtilisateurAuthentifie chefEquipe,
                                     @Valid @RequestBody SignalerIncidentRequest requete) {
        return IncidentReponse.depuis(incidentService.signaler(
                requete.tourneeId(), chefEquipe.id(), requete.description(), requete.gravite()));
    }

    @PostMapping("/{id}/resoudre")
    @PreAuthorize("hasAnyRole('CHEF_EQUIPE', 'RESPONSABLE_LOGISTIQUE')")
    public IncidentReponse resoudre(@PathVariable String id) {
        return IncidentReponse.depuis(incidentService.resoudre(id));
    }

    @GetMapping("/tournee/{tourneeId}")
    // RC13: the ResponsableCollecte follows the planned tournées, incidents included.
    @PreAuthorize("hasAnyRole('CHEF_EQUIPE', 'RESPONSABLE_LOGISTIQUE', 'RESPONSABLE_COLLECTE')")
    public List<IncidentReponse> listerPourTournee(@PathVariable String tourneeId) {
        return incidentService.listerPourTournee(tourneeId).stream().map(IncidentReponse::depuis).toList();
    }

    @GetMapping("/ouverts")
    @PreAuthorize("hasRole('RESPONSABLE_LOGISTIQUE')")
    public List<IncidentReponse> listerOuverts() {
        return incidentService.listerOuverts().stream().map(IncidentReponse::depuis).toList();
    }
}
