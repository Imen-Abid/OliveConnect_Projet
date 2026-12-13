package com.oliveconnect.controller.planification;

import com.oliveconnect.entity.enums.StatutTournee;
import com.oliveconnect.entity.planification.Tournee;
import com.oliveconnect.security.UtilisateurAuthentifie;
import com.oliveconnect.controller.vergers.DemandeRecolteReponse;
import com.oliveconnect.service.planification.CalendrierService;
import com.oliveconnect.service.planification.PerformanceService;
import com.oliveconnect.service.planification.SuiviTourneeService;
import com.oliveconnect.service.planification.TourneeService;
import com.oliveconnect.service.vergers.PrioriteService;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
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

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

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
    private final PerformanceService performanceService;
    private final PrioriteService prioriteService;
    private final SuiviTourneeService suiviTourneeService;
    private final CalendrierService calendrierService;

    public TourneeController(TourneeService tourneeService, PerformanceService performanceService,
                             PrioriteService prioriteService, SuiviTourneeService suiviTourneeService,
                             CalendrierService calendrierService) {
        this.calendrierService = calendrierService;
        this.tourneeService = tourneeService;
        this.performanceService = performanceService;
        this.prioriteService = prioriteService;
        this.suiviTourneeService = suiviTourneeService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('RESPONSABLE_COLLECTE')")
    public TourneeReponse planifier(@Valid @RequestBody PlanifierTourneeRequest requete) {
        Tournee tournee = tourneeService.planifierTournee(requete.chefEquipeId(), requete.datePrevue(), requete.demandeIds(),
                requete.pressoirId());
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
        List<Tournee> tournees = tourneeService.listerParStatut(statut);
        Map<String, String> chefs = prioriteService.nomsUtilisateurs(tournees.stream().map(Tournee::getChefEquipeId).toList());
        return tournees.stream().map(t -> TourneeReponse.depuis(t, chefs.get(t.getChefEquipeId()))).toList();
    }

    /** RL06 "Consulter le calendrier des tournées": debut to fin included, 62 days at most. */
    @GetMapping("/calendrier")
    @PreAuthorize("hasAnyRole('RESPONSABLE_LOGISTIQUE', 'RESPONSABLE_COLLECTE')")
    public List<CalendrierTourneeReponse> calendrier(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate debut,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fin) {
        return calendrierService.calendrier(debut, fin).stream().map(CalendrierTourneeReponse::depuis).toList();
    }

    /** RC10: the chefs d'équipe a tournée can be given to. */
    @GetMapping("/chefs-equipe")
    @PreAuthorize("hasRole('RESPONSABLE_COLLECTE')")
    public List<ChefEquipeReponse> listerChefsEquipe() {
        return tourneeService.listerChefsEquipeActifs().stream().map(ChefEquipeReponse::depuis).toList();
    }

    /** RC14 "Consulter les performances". */
    @GetMapping("/performances")
    @PreAuthorize("hasRole('RESPONSABLE_COLLECTE')")
    public PerformancesReponse performances() {
        PerformanceService.Bilan bilan = performanceService.calculer();
        Map<String, String> chefs = prioriteService.nomsUtilisateurs(
                bilan.tournees().stream().map(p -> p.tournee().getChefEquipeId()).toList());
        return PerformancesReponse.depuis(bilan, chefs);
    }

    /** RC13: the demandes of a tournée, with verger and agriculteur names (a chef d'équipe: only their own tournées). */
    @GetMapping("/{id}/demandes")
    @PreAuthorize("hasAnyRole('CHEF_EQUIPE', 'RESPONSABLE_COLLECTE', 'RESPONSABLE_LOGISTIQUE')")
    public List<DemandeRecolteReponse> demandesDeLaTournee(@AuthenticationPrincipal UtilisateurAuthentifie utilisateur,
                                                           @PathVariable String id) {
        if (estChefEquipe(utilisateur)) {
            suiviTourneeService.consulter(id, utilisateur.id());
        }
        return prioriteService.enrichir(tourneeService.demandesDeLaTournee(id)).stream()
                .map(DemandeRecolteReponse::depuis).toList();
    }

    /**
     * CE03/CE04/CE06 (the chef d'équipe, own tournées only) and RC13: the
     * vergers to collect with their characteristics and progress, the
     * resources and the journal.
     */
    @GetMapping("/{id}/suivi")
    @PreAuthorize("hasAnyRole('CHEF_EQUIPE', 'RESPONSABLE_COLLECTE')")
    public SuiviTourneeReponse suivi(@AuthenticationPrincipal UtilisateurAuthentifie utilisateur, @PathVariable String id) {
        return SuiviTourneeReponse.depuis(suiviTourneeService.consulter(id, estChefEquipe(utilisateur) ? utilisateur.id() : null));
    }

    /** CE06/CE08: the team starts on this verger. */
    @PostMapping("/{id}/collectes/{demandeId}/commencer")
    @PreAuthorize("hasRole('CHEF_EQUIPE')")
    public SuiviTourneeReponse commencerCollecte(@AuthenticationPrincipal UtilisateurAuthentifie chefEquipe,
                                                 @PathVariable String id, @PathVariable String demandeId) {
        suiviTourneeService.commencer(id, demandeId, chefEquipe.id());
        return SuiviTourneeReponse.depuis(suiviTourneeService.consulter(id, chefEquipe.id()));
    }

    /** CE07/CE08: this verger is done, with the quantity collected there. */
    @PostMapping("/{id}/collectes/{demandeId}/terminer")
    @PreAuthorize("hasRole('CHEF_EQUIPE')")
    public SuiviTourneeReponse terminerCollecte(@AuthenticationPrincipal UtilisateurAuthentifie chefEquipe,
                                                @PathVariable String id, @PathVariable String demandeId,
                                                @Valid @RequestBody TerminerCollecteRequest requete) {
        suiviTourneeService.terminer(id, demandeId, chefEquipe.id(), requete.quantiteRecoltee(), requete.commentaire());
        return SuiviTourneeReponse.depuis(suiviTourneeService.consulter(id, chefEquipe.id()));
    }

    /** CE06: this verger will not be collected in this tournée; its demande goes back to the RC. */
    @PostMapping("/{id}/collectes/{demandeId}/non-realisee")
    @PreAuthorize("hasRole('CHEF_EQUIPE')")
    public SuiviTourneeReponse collecteNonRealisee(@AuthenticationPrincipal UtilisateurAuthentifie chefEquipe,
                                                   @PathVariable String id, @PathVariable String demandeId,
                                                   @Valid @RequestBody MessageRequest requete) {
        suiviTourneeService.declarerNonRealisee(id, demandeId, chefEquipe.id(), requete.message());
        return SuiviTourneeReponse.depuis(suiviTourneeService.consulter(id, chefEquipe.id()));
    }

    /** CE06: a progress message for the responsables collecte. */
    @PostMapping("/{id}/avancement")
    @PreAuthorize("hasRole('CHEF_EQUIPE')")
    public Map<String, Integer> pointAvancement(@AuthenticationPrincipal UtilisateurAuthentifie chefEquipe,
                                                @PathVariable String id, @Valid @RequestBody MessageRequest requete) {
        return Map.of("responsablesNotifies", suiviTourneeService.envoyerPointAvancement(id, chefEquipe.id(), requete.message()));
    }

    private static boolean estChefEquipe(UtilisateurAuthentifie utilisateur) {
        return utilisateur != null && "CHEF_EQUIPE".equals(utilisateur.role());
    }

    /** RC09/RC15: re-plan a PLANIFIEE tournée (date, chef d'équipe, demandes). */
    @PutMapping("/{id}")
    @PreAuthorize("hasRole('RESPONSABLE_COLLECTE')")
    public TourneeReponse modifier(@PathVariable String id, @Valid @RequestBody ModifierTourneeRequest requete) {
        return TourneeReponse.depuis(tourneeService.modifierTournee(id, requete.chefEquipeId(), requete.datePrevue(),
                requete.demandeIds(), requete.pressoirId()));
    }

    /** RC15: cancel a PLANIFIEE tournée; its demandes go back to "à planifier", its resources are released. */
    @PostMapping("/{id}/annuler")
    @PreAuthorize("hasRole('RESPONSABLE_COLLECTE')")
    public TourneeReponse annuler(@PathVariable String id, @Valid @RequestBody(required = false) AnnulerTourneeRequest requete) {
        return TourneeReponse.depuis(tourneeService.annulerTournee(id, requete != null ? requete.motif() : null));
    }

    /** RC12: ask the responsables logistique for resources for this tournée (they do the affectation). */
    @PostMapping("/{id}/demander-ressources")
    @PreAuthorize("hasRole('RESPONSABLE_COLLECTE')")
    public Map<String, Integer> demanderRessources(@PathVariable String id, @Valid @RequestBody DemanderRessourcesRequest requete) {
        return Map.of("responsablesNotifies", tourneeService.demanderRessources(id, requete.message()));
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
