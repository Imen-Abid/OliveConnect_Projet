package com.oliveconnect.controller.planification;

import com.oliveconnect.entity.enums.StatutTournee;
import com.oliveconnect.entity.planification.Tournee;
import com.oliveconnect.security.UtilisateurAuthentifie;
import com.oliveconnect.service.planification.TourneeService;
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

import java.util.List;

/**
 * RC09/RC10 "planifier les collectes/constituer les tournées" (the
 * ResponsableCollecte's job) vs. CE05/CE07/CE10 (the ChefEquipe actually
 * running the tournee once planned) -- two different roles on the same
 * resource, same split as step 19's demandes/alertes. consulterDetails is
 * opened to all three planification roles since a tournee's details are
 * routinely needed by ChefEquipe, ResponsableCollecte, and
 * ResponsableLogistique alike (the latter when deciding what to affect to it).
 */
@RestController
@RequestMapping("/api/tournees")
public class TourneeController {

    private final TourneeService tourneeService;

    public TourneeController(TourneeService tourneeService) {
        this.tourneeService = tourneeService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('RESPONSABLE_COLLECTE')")
    public TourneeReponse planifier(@Valid @RequestBody PlanifierTourneeRequest requete) {
        Tournee tournee = tourneeService.planifierTournee(requete.chefEquipeId(), requete.datePrevue(), requete.demandeIds());
        return TourneeReponse.depuis(tournee);
    }

    @GetMapping("/moi")
    @PreAuthorize("hasRole('CHEF_EQUIPE')")
    public List<TourneeReponse> mesTournees(@AuthenticationPrincipal UtilisateurAuthentifie chefEquipe) {
        return tourneeService.listerTourneesAffectees(chefEquipe.id()).stream().map(TourneeReponse::depuis).toList();
    }

    @GetMapping
    @PreAuthorize("hasRole('RESPONSABLE_COLLECTE')")
    public List<TourneeReponse> listerParStatut(@RequestParam StatutTournee statut) {
        return tourneeService.listerParStatut(statut).stream().map(TourneeReponse::depuis).toList();
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('CHEF_EQUIPE', 'RESPONSABLE_COLLECTE', 'RESPONSABLE_LOGISTIQUE')")
    public TourneeReponse consulterDetails(@PathVariable String id) {
        return TourneeReponse.depuis(tourneeService.consulterDetails(id));
    }

    @PostMapping("/{id}/demarrer")
    @PreAuthorize("hasRole('CHEF_EQUIPE')")
    public TourneeReponse demarrer(@AuthenticationPrincipal UtilisateurAuthentifie chefEquipe, @PathVariable String id) {
        return TourneeReponse.depuis(tourneeService.demarrerTournee(id, chefEquipe.id()));
    }

    @PutMapping("/{id}/quantite")
    @PreAuthorize("hasRole('CHEF_EQUIPE')")
    public TourneeReponse enregistrerQuantite(@AuthenticationPrincipal UtilisateurAuthentifie chefEquipe,
                                               @PathVariable String id, @Valid @RequestBody EnregistrerQuantiteRequest requete) {
        return TourneeReponse.depuis(tourneeService.enregistrerQuantiteRecoltee(id, chefEquipe.id(), requete.quantiteReelle()));
    }

    @PostMapping("/{id}/cloturer")
    @PreAuthorize("hasRole('CHEF_EQUIPE')")
    public TourneeReponse cloturer(@AuthenticationPrincipal UtilisateurAuthentifie chefEquipe, @PathVariable String id) {
        return TourneeReponse.depuis(tourneeService.cloturerTournee(id, chefEquipe.id()));
    }
}
