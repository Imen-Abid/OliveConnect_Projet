package com.oliveconnect.controller.vergers;

import com.oliveconnect.entity.vergers.Alerte;
import com.oliveconnect.security.UtilisateurAuthentifie;
import com.oliveconnect.service.vergers.AlerteService;
import jakarta.validation.Valid;
import org.springframework.data.mongodb.core.geo.GeoJsonPoint;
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
 * A06/A07 (an Agriculteur signalling something about their own verger) vs.
 * RC06 (a ResponsableCollecte triaging the queue) -- same split as
 * DemandeRecolteController. listerPourVerger stays staff-only here: unlike
 * the demandes/vergers read-endpoints, AlerteService#listerPourVerger does
 * no ownership check at all, so exposing it to AGRICULTEUR too would let
 * anyone read any verger's alert history just by knowing its id.
 */
@RestController
@RequestMapping("/api/alertes")
public class AlerteController {

    private final AlerteService alerteService;

    public AlerteController(AlerteService alerteService) {
        this.alerteService = alerteService;
    }

    @PostMapping("/maturite")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('AGRICULTEUR')")
    public AlerteReponse signalerMaturite(@AuthenticationPrincipal UtilisateurAuthentifie agriculteur,
                                           @Valid @RequestBody SignalerMaturiteRequest requete) {
        GeoJsonPoint localisation = versLocalisation(requete.longitude(), requete.latitude());
        Alerte alerte = alerteService.signalerMaturite(agriculteur.id(), requete.vergerId(), requete.description(), localisation);
        return AlerteReponse.depuis(alerte);
    }

    @PostMapping("/probleme")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('AGRICULTEUR')")
    public AlerteReponse signalerProbleme(@AuthenticationPrincipal UtilisateurAuthentifie agriculteur,
                                           @Valid @RequestBody SignalerProblemeRequest requete) {
        GeoJsonPoint localisation = versLocalisation(requete.longitude(), requete.latitude());
        Alerte alerte = alerteService.signalerProbleme(agriculteur.id(), requete.vergerId(), requete.type(), requete.description(), localisation);
        return AlerteReponse.depuis(alerte);
    }

    @GetMapping("/nouvelles")
    @PreAuthorize("hasRole('RESPONSABLE_COLLECTE')")
    public List<AlerteReponse> listerNouvelles() {
        return alerteService.listerNouvelles().stream().map(AlerteReponse::depuis).toList();
    }

    @GetMapping("/verger/{vergerId}")
    @PreAuthorize("hasRole('RESPONSABLE_COLLECTE')")
    public List<AlerteReponse> listerPourVerger(@PathVariable String vergerId) {
        return alerteService.listerPourVerger(vergerId).stream().map(AlerteReponse::depuis).toList();
    }

    @PostMapping("/{id}/prendre-en-charge")
    @PreAuthorize("hasRole('RESPONSABLE_COLLECTE')")
    public AlerteReponse prendreEnCharge(@AuthenticationPrincipal UtilisateurAuthentifie responsable, @PathVariable String id) {
        Alerte alerte = alerteService.prendreEnCharge(id, responsable.id());
        return AlerteReponse.depuis(alerte);
    }

    @PostMapping("/{id}/cloturer")
    @PreAuthorize("hasRole('RESPONSABLE_COLLECTE')")
    public AlerteReponse cloturer(@PathVariable String id) {
        Alerte alerte = alerteService.cloturer(id);
        return AlerteReponse.depuis(alerte);
    }

    private GeoJsonPoint versLocalisation(Double longitude, Double latitude) {
        return (longitude != null && latitude != null) ? new GeoJsonPoint(longitude, latitude) : null;
    }
}
