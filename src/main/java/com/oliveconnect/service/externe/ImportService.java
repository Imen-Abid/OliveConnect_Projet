package com.oliveconnect.service.externe;

import com.oliveconnect.entity.enums.StatutAlerte;
import com.oliveconnect.entity.enums.TypeAlerte;
import com.oliveconnect.entity.externe.CapteurMaturite;
import com.oliveconnect.entity.externe.MesureMaturite;
import com.oliveconnect.entity.externe.MesureMeteo;
import com.oliveconnect.entity.externe.ServiceMeteo;
import com.oliveconnect.entity.vergers.Alerte;
import com.oliveconnect.entity.vergers.Verger;
import com.oliveconnect.repository.externe.CapteurMaturiteRepository;
import com.oliveconnect.repository.externe.MesureMaturiteRepository;
import com.oliveconnect.repository.externe.MesureMeteoRepository;
import com.oliveconnect.repository.externe.ServiceMeteoRepository;
import com.oliveconnect.repository.vergers.AlerteRepository;
import com.oliveconnect.repository.vergers.VergerRepository;
import com.oliveconnect.service.vergers.AlerteService;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * AD06.1/AD06.2 "Importer les données externes" + "Contrôler la conformité
 * des données". Each importerXxx method validates one record and either
 * persists it or rejects it with a clear reason. AD07 "Superviser les
 * imports" (a proper run log of successes/errors) isn't built here -- that
 * would need a new collection the diagram doesn't define, so rejections
 * are just exceptions the caller (ImportScheduler) decides what to do with,
 * not a tracked audit trail. Flagged, not silently skipped.
 */
@Service
public class ImportService {

    private static final double SEUIL_MATURITE_ALERTE = 85.0;

    private final MesureMeteoRepository mesureMeteoRepository;
    private final MesureMaturiteRepository mesureMaturiteRepository;
    private final ServiceMeteoRepository serviceMeteoRepository;
    private final CapteurMaturiteRepository capteurMaturiteRepository;
    private final VergerRepository vergerRepository;
    private final AlerteRepository alerteRepository;
    private final AlerteService alerteService;

    public ImportService(MesureMeteoRepository mesureMeteoRepository, MesureMaturiteRepository mesureMaturiteRepository,
                          ServiceMeteoRepository serviceMeteoRepository, CapteurMaturiteRepository capteurMaturiteRepository,
                          VergerRepository vergerRepository, AlerteRepository alerteRepository, AlerteService alerteService) {
        this.mesureMeteoRepository = mesureMeteoRepository;
        this.mesureMaturiteRepository = mesureMaturiteRepository;
        this.serviceMeteoRepository = serviceMeteoRepository;
        this.capteurMaturiteRepository = capteurMaturiteRepository;
        this.vergerRepository = vergerRepository;
        this.alerteRepository = alerteRepository;
        this.alerteService = alerteService;
    }

    /**
     * MET01/MET03. Deliberately does NOT auto-generate an Alerte, even for
     * heavy rainfall -- the spec's own worked example is explicit: "La
     * décision de modifier une tournée appartient au responsable de
     * collecte : le service météo ne planifie pas lui-même les collectes."
     * The data is imported; a human decides what, if anything, to do with it.
     */
    public MesureMeteo importerMesureMeteo(MesureMeteoImportee ligne) {
        ServiceMeteo source = serviceMeteoRepository.findByNom(ligne.sourceNom())
                .orElseThrow(() -> new IllegalArgumentException("Source météo inconnue: " + ligne.sourceNom()));

        if (ligne.temperature() == null || ligne.temperature() < -20 || ligne.temperature() > 55) {
            throw new IllegalArgumentException("Température hors plage plausible: " + ligne.temperature());
        }
        if (ligne.humidite() == null || ligne.humidite() < 0 || ligne.humidite() > 100) {
            throw new IllegalArgumentException("Humidité hors plage plausible: " + ligne.humidite());
        }
        if (ligne.precipitation() == null || ligne.precipitation() < 0) {
            throw new IllegalArgumentException("Précipitation négative invalide: " + ligne.precipitation());
        }

        boolean dejaImportee = mesureMeteoRepository.findBySourceIdOrderByDateMesureDesc(source.getId()).stream()
                .anyMatch(m -> m.getDateMesure().equals(ligne.dateMesure()));
        if (dejaImportee) {
            throw new IllegalStateException("Mesure déjà importée pour cette source à cette date: " + ligne.dateMesure());
        }

        MesureMeteo mesure = new MesureMeteo();
        mesure.setSourceId(source.getId());
        mesure.setTemperature(ligne.temperature());
        mesure.setHumidite(ligne.humidite());
        mesure.setPrecipitation(ligne.precipitation());
        mesure.setDateMesure(ligne.dateMesure());
        return mesureMeteoRepository.save(mesure);
    }

    /**
     * CAP02/CAP03 + RC07/RC08. Unlike weather, auto-alerting here IS
     * explicitly called for by the planning doc's own analysis of
     * @Scheduled's role: "indispensable... pour déclencher des alertes
     * automatiques (maturité dépassant un seuil...)". De-duplicates against
     * any already-open MATURITE alerte for the same verger, so a periodic
     * re-import doesn't spam a new alert every run while the reading stays
     * above threshold.
     */
    public MesureMaturite importerMesureMaturite(MesureMaturiteImportee ligne) {
        if (ligne.indiceMaturite() == null || ligne.indiceMaturite() < 0 || ligne.indiceMaturite() > 100) {
            throw new IllegalArgumentException("Indice de maturité hors plage plausible: " + ligne.indiceMaturite());
        }
        CapteurMaturite capteur = capteurMaturiteRepository.findByNom(ligne.capteurNom())
                .orElseThrow(() -> new IllegalArgumentException("Capteur inconnu: " + ligne.capteurNom()));
        Verger verger = vergerRepository.findByNom(ligne.vergerNom())
                .orElseThrow(() -> new IllegalArgumentException("Verger inconnu: " + ligne.vergerNom()));

        boolean dejaImportee = mesureMaturiteRepository.findByCapteurId(capteur.getId()).stream()
                .anyMatch(m -> m.getDateMesure().equals(ligne.dateMesure()));
        if (dejaImportee) {
            throw new IllegalStateException("Mesure déjà importée pour ce capteur à cette date: " + ligne.dateMesure());
        }

        MesureMaturite mesure = new MesureMaturite();
        mesure.setCapteurId(capteur.getId());
        mesure.setVergerId(verger.getId());
        mesure.setIndiceMaturite(ligne.indiceMaturite());
        mesure.setDateMesure(ligne.dateMesure());
        MesureMaturite sauvegardee = mesureMaturiteRepository.save(mesure);

        if (ligne.indiceMaturite() >= SEUIL_MATURITE_ALERTE && !aDejaUneAlerteMaturiteOuverte(verger.getId())) {
            alerteService.signalerAutomatiquement(verger.getId(), TypeAlerte.MATURITE,
                    "Maturité optimale détectée automatiquement (indice " + ligne.indiceMaturite()
                            + ") par " + capteur.getNom() + ".");
        }

        return sauvegardee;
    }

    private boolean aDejaUneAlerteMaturiteOuverte(String vergerId) {
        List<Alerte> alertes = alerteRepository.findByVergerId(vergerId);
        return alertes.stream().anyMatch(a -> a.getTypeAlerte() == TypeAlerte.MATURITE
                && a.getStatutAlerte() != StatutAlerte.TRAITEE);
    }
}
