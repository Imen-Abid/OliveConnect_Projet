package com.oliveconnect.controller.externe;

import com.oliveconnect.exception.RessourceIntrouvableException;
import com.oliveconnect.service.externe.ImportService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * AD07 "superviser les imports" (raw weather history, ADMINISTRATEUR-only --
 * no other role has a documented need for it) vs. RC07/RC08 "prioriser les
 * vergers" (a verger's maturity reading, which IS explicitly a
 * ResponsableCollecte use case). The per-capteur diagnostic view stays
 * Administrateur-only for the same reason the raw weather history does.
 */
@RestController
@RequestMapping("/api/mesures")
public class MesureController {

    private final ImportService importService;

    public MesureController(ImportService importService) {
        this.importService = importService;
    }

    /**
     * RC07 "Consulter les données de maturité": "exploiter les données provenant des capteurs
     * et du service externe" -- the ResponsableCollecte reads the weather too, not just the admin.
     */
    @GetMapping("/meteo")
    @PreAuthorize("hasAnyRole('ADMINISTRATEUR', 'RESPONSABLE_COLLECTE')")
    public List<MeteoSourceReponse> meteoActuelle() {
        return importService.meteoActuelle().stream().map(MeteoSourceReponse::depuis).toList();
    }

    @GetMapping("/meteo/source/{sourceId}")
    @PreAuthorize("hasAnyRole('ADMINISTRATEUR', 'RESPONSABLE_COLLECTE')")
    public List<MesureMeteoReponse> historiqueMeteo(@PathVariable String sourceId) {
        return importService.historiqueMeteo(sourceId).stream().map(MesureMeteoReponse::depuis).toList();
    }

    @GetMapping("/meteo/source/{sourceId}/derniere")
    @PreAuthorize("hasAnyRole('ADMINISTRATEUR', 'RESPONSABLE_COLLECTE')")
    public MesureMeteoReponse derniereMeteo(@PathVariable String sourceId) {
        return importService.dernierMeteo(sourceId).map(MesureMeteoReponse::depuis)
                .orElseThrow(() -> new RessourceIntrouvableException("Aucune mesure météo pour cette source: " + sourceId));
    }

    @GetMapping("/maturite/verger/{vergerId}")
    @PreAuthorize("hasRole('RESPONSABLE_COLLECTE')")
    public List<MesureMaturiteReponse> historiqueMaturitePourVerger(@PathVariable String vergerId) {
        return importService.historiqueMaturitePourVerger(vergerId).stream().map(MesureMaturiteReponse::depuis).toList();
    }

    @GetMapping("/maturite/verger/{vergerId}/derniere")
    @PreAuthorize("hasRole('RESPONSABLE_COLLECTE')")
    public MesureMaturiteReponse derniereMaturitePourVerger(@PathVariable String vergerId) {
        return importService.derniereMaturitePourVerger(vergerId).map(MesureMaturiteReponse::depuis)
                .orElseThrow(() -> new RessourceIntrouvableException("Aucune mesure de maturité pour ce verger: " + vergerId));
    }

    @GetMapping("/maturite/capteur/{capteurId}")
    @PreAuthorize("hasRole('ADMINISTRATEUR')")
    public List<MesureMaturiteReponse> historiqueMaturitePourCapteur(@PathVariable String capteurId) {
        return importService.historiqueMaturitePourCapteur(capteurId).stream().map(MesureMaturiteReponse::depuis).toList();
    }
}
