package com.oliveconnect.controller.pressoirs;

import com.oliveconnect.entity.enums.StatutReception;
import com.oliveconnect.entity.pressoirs.Pressoir;
import com.oliveconnect.entity.pressoirs.Reception;
import com.oliveconnect.exception.RessourceIntrouvableException;
import com.oliveconnect.security.UtilisateurAuthentifie;
import com.oliveconnect.service.pressoirs.PerformancePressoir;
import com.oliveconnect.service.pressoirs.PressoirService;
import com.oliveconnect.service.pressoirs.ReceptionService;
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

import com.oliveconnect.service.pressoirs.LivraisonService;

import java.time.LocalDate;
import java.util.List;

/**
 * RP03-RP07/RP10 -- every mutation here is RESPONSABLE_PRESSOIR-only with
 * ownership checked service-side (exigerResponsable, including the
 * ajouterPesee gap closed in this same step). "/moi/historique" and
 * "/moi/performances" deliberately don't take a pressoirId path/query
 * parameter at all: ReceptionService#listerHistorique and
 * consulterPerformances do no ownership check themselves (they just filter
 * by whatever pressoirId they're given), so resolving the caller's own
 * pressoir here -- instead of trusting a client-supplied id -- is what
 * actually scopes these reads to "my own pressoir" rather than "any pressoir
 * whose id I happen to guess". listerParStatut stays ADMINISTRATEUR-only: it
 * spans every pressoir by design, not just one responsable's own.
 */
@RestController
@RequestMapping("/api/receptions")
public class ReceptionController {

    private final ReceptionService receptionService;
    private final PressoirService pressoirService;
    private final LivraisonService livraisonService;

    public ReceptionController(ReceptionService receptionService, PressoirService pressoirService,
                               LivraisonService livraisonService) {
        this.receptionService = receptionService;
        this.pressoirService = pressoirService;
        this.livraisonService = livraisonService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('RESPONSABLE_PRESSOIR')")
    public ReceptionReponse confirmer(@AuthenticationPrincipal UtilisateurAuthentifie responsable,
                                       @Valid @RequestBody ConfirmerReceptionRequest requete) {
        Reception reception = receptionService.confirmerReception(requete.pressoirId(), requete.tourneeId(), responsable.id(),
                requete.poidsBrut(), requete.poidsNet(),
                requete.pesees() == null ? null : requete.pesees().stream()
                        .map(p -> new ReceptionService.PeseeSaisie(p.demandeId(), p.poidsBrut(), p.poidsNet())).toList(),
                requete.qualiteGlobale(), requete.tauxOlivesAbimees(),
                requete.tauxImpuretes(), requete.indiceMaturite(), requete.observation());
        return ReceptionReponse.depuis(reception);
    }

    @PostMapping("/{id}/pesees")
    @PreAuthorize("hasRole('RESPONSABLE_PRESSOIR')")
    public ReceptionReponse ajouterPesee(@AuthenticationPrincipal UtilisateurAuthentifie responsable,
                                          @PathVariable String id, @Valid @RequestBody AjouterPeseeRequest requete) {
        Reception reception = receptionService.ajouterPesee(id, responsable.id(), requete.poidsBrut(), requete.poidsNet(), requete.demandeId());
        return ReceptionReponse.depuis(reception);
    }

    @PutMapping("/{id}/qualite")
    @PreAuthorize("hasRole('RESPONSABLE_PRESSOIR')")
    public ReceptionReponse enregistrerQualite(@AuthenticationPrincipal UtilisateurAuthentifie responsable,
                                                @PathVariable String id, @Valid @RequestBody EnregistrerQualiteRequest requete) {
        Reception reception = receptionService.enregistrerQualite(id, responsable.id(),
                requete.qualiteGlobale(), requete.tauxOlivesAbimees(), requete.tauxImpuretes());
        return ReceptionReponse.depuis(reception);
    }

    @PostMapping("/{id}/refuser")
    @PreAuthorize("hasRole('RESPONSABLE_PRESSOIR')")
    public ReceptionReponse refuser(@AuthenticationPrincipal UtilisateurAuthentifie responsable, @PathVariable String id,
                                    @Valid @RequestBody(required = false) RefuserReceptionRequest requete) {
        Reception reception = receptionService.refuser(id, responsable.id(), requete != null ? requete.motif() : null);
        return ReceptionReponse.depuis(reception);
    }

    @GetMapping("/moi/historique")
    @PreAuthorize("hasRole('RESPONSABLE_PRESSOIR')")
    public List<ReceptionReponse> monHistorique(@AuthenticationPrincipal UtilisateurAuthentifie responsable,
                                                @RequestParam(required = false) LocalDate debut,
                                                @RequestParam(required = false) LocalDate fin) {
        Pressoir pressoir = monPressoirOuEchouer(responsable);
        return livraisonService.historique(pressoir, debut, fin).stream().map(ReceptionReponse::depuis).toList();
    }

    /** RP02 "Consulter les livraisons prévues": the tournées heading to the caller's pressoir, not received yet. */
    @GetMapping("/moi/livraisons")
    @PreAuthorize("hasRole('RESPONSABLE_PRESSOIR')")
    public List<LivraisonReponse> mesLivraisons(@AuthenticationPrincipal UtilisateurAuthentifie responsable) {
        Pressoir pressoir = monPressoirOuEchouer(responsable);
        return livraisonService.livraisonsAttendues(pressoir).stream().map(LivraisonReponse::depuis).toList();
    }

    @GetMapping("/moi/performances")
    @PreAuthorize("hasRole('RESPONSABLE_PRESSOIR')")
    public ReceptionService.Bilan mesPerformances(@AuthenticationPrincipal UtilisateurAuthentifie responsable,
                                                  @RequestParam(required = false) LocalDate debut,
                                                  @RequestParam(required = false) LocalDate fin) {
        Pressoir pressoir = monPressoirOuEchouer(responsable);
        LocalDate a = fin != null ? fin : LocalDate.now();
        return receptionService.bilan(pressoir, debut != null ? debut : a.minusDays(29), a);
    }

    @GetMapping
    @PreAuthorize("hasRole('ADMINISTRATEUR')")
    public List<ReceptionReponse> listerParStatut(@RequestParam StatutReception statut) {
        return receptionService.listerParStatut(statut).stream().map(ReceptionReponse::depuis).toList();
    }

    private Pressoir monPressoirOuEchouer(UtilisateurAuthentifie responsable) {
        return pressoirService.trouverParResponsable(responsable.id())
                .orElseThrow(() -> new RessourceIntrouvableException("Aucun pressoir associé à ce responsable."));
    }
}
