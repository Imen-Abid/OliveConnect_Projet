package com.oliveconnect.controller.vergers;

import com.oliveconnect.entity.enums.StatutVerger;
import com.oliveconnect.entity.vergers.Verger;
import com.oliveconnect.security.UtilisateurAuthentifie;
import com.oliveconnect.service.vergers.PrioriteService;
import com.oliveconnect.service.vergers.VergerService;
import jakarta.validation.Valid;
import org.springframework.data.mongodb.core.geo.GeoJsonPoint;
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
 * "/recherche" is the one genuinely public endpoint here (V03/V04 "carte
 * publique des vergers") -- permitAll is wired in SecurityConfig for it,
 * same treatment as step 18's POST /api/inscriptions. Everything else
 * requires a token: AGRICULTEUR for a verger's own CRUD, RESPONSABLE_COLLECTE
 * for the cross-agriculteur status view (RC08 "prioriser les vergers").
 */
@RestController
@RequestMapping("/api/vergers")
public class VergerController {

    private final VergerService vergerService;
    private final PrioriteService prioriteService;

    public VergerController(VergerService vergerService, PrioriteService prioriteService) {
        this.vergerService = vergerService;
        this.prioriteService = prioriteService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('AGRICULTEUR')")
    public VergerReponse declarer(@AuthenticationPrincipal UtilisateurAuthentifie agriculteur,
                                   @Valid @RequestBody DeclarerVergerRequest requete) {
        Verger verger = vergerService.declarerVerger(agriculteur.id(), requete.nom(),
                new GeoJsonPoint(requete.longitude(), requete.latitude()), requete.superficie(), requete.rendementEstime());
        return VergerReponse.depuis(verger);
    }

    @GetMapping("/moi")
    @PreAuthorize("hasRole('AGRICULTEUR')")
    public List<VergerReponse> mesVergers(@AuthenticationPrincipal UtilisateurAuthentifie agriculteur) {
        return vergerService.listerMesVergers(agriculteur.id()).stream().map(VergerReponse::depuis).toList();
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('AGRICULTEUR')")
    public VergerReponse modifier(@AuthenticationPrincipal UtilisateurAuthentifie agriculteur,
                                   @PathVariable String id, @Valid @RequestBody ModifierVergerRequest requete) {
        Verger verger = vergerService.modifierVerger(id, agriculteur.id(), requete.nom(), requete.superficie(), requete.rendementEstime());
        return VergerReponse.depuis(verger);
    }

    @GetMapping("/recherche")
    public List<VergerReponse> rechercherParProximite(@RequestParam double longitude, @RequestParam double latitude,
                                                        @RequestParam double rayonKm) {
        return vergerService.rechercherParProximite(longitude, latitude, rayonKm).stream().map(VergerReponse::depuis).toList();
    }

    @GetMapping
    @PreAuthorize("hasRole('RESPONSABLE_COLLECTE')")
    public List<VergerReponse> listerParStatut(@RequestParam StatutVerger statut) {
        return vergerService.listerParStatut(statut).stream().map(VergerReponse::depuis).toList();
    }

    /** RC08 "Prioriser les vergers": by urgency, maturity and wished-date constraints, with the reasons. */
    @GetMapping("/priorites")
    @PreAuthorize("hasRole('RESPONSABLE_COLLECTE')")
    public List<PrioriteVergerReponse> prioriser() {
        return prioriteService.prioriserVergers().stream().map(PrioriteVergerReponse::depuis).toList();
    }
}
