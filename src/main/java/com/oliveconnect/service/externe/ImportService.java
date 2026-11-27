package com.oliveconnect.service.externe;

import com.oliveconnect.entity.enums.StatutAlerte;
import com.oliveconnect.entity.enums.TypeAlerte;
import com.oliveconnect.entity.externe.CapteurMaturite;
import com.oliveconnect.entity.externe.MesureMaturite;
import com.oliveconnect.entity.externe.MesureMeteo;
import com.oliveconnect.entity.externe.ServiceMeteo;
import com.oliveconnect.entity.vergers.Verger;
import com.oliveconnect.exception.ConflitMetierException;
import com.oliveconnect.exception.RequeteInvalideException;
import com.oliveconnect.exception.RessourceIntrouvableException;
import com.oliveconnect.repository.externe.CapteurMaturiteRepository;
import com.oliveconnect.repository.externe.MesureMaturiteRepository;
import com.oliveconnect.repository.externe.MesureMeteoRepository;
import com.oliveconnect.repository.externe.ServiceMeteoRepository;
import com.oliveconnect.repository.vergers.AlerteRepository;
import com.oliveconnect.repository.vergers.VergerRepository;
import com.oliveconnect.service.vergers.AlerteService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Optional;

/**
 * AD06.1/AD06.2 "Importer les données externes" + "Contrôler la conformité
 * des données". Each importerXxx method validates one record and either
 * persists it or rejects it with a clear reason. AD07 "Superviser les
 * imports" (a proper run log of successes/errors, queryable by an
 * Administrateur) isn't built here -- that would need a new collection the
 * diagram doesn't define. What IS here now: every rejection is logged (see
 * ImportScheduler), which is the minimum AD07 needs to be satisfiable at
 * all via log inspection, even without a dedicated audit collection.
 */
@Slf4j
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
                .orElseThrow(() -> new RessourceIntrouvableException("Source météo inconnue: " + ligne.sourceNom()));

        // RequeteInvalideException here, not RessourceIntrouvableException above: these
        // three aren't "not found", they're AD06.2 conformity failures on the data itself.
        if (ligne.temperature() == null || ligne.temperature() < -20 || ligne.temperature() > 55) {
            throw new RequeteInvalideException("Température hors plage plausible: " + ligne.temperature());
        }
        if (ligne.humidite() == null || ligne.humidite() < 0 || ligne.humidite() > 100) {
            throw new RequeteInvalideException("Humidité hors plage plausible: " + ligne.humidite());
        }
        if (ligne.precipitation() == null || ligne.precipitation() < 0) {
            throw new RequeteInvalideException("Précipitation négative invalide: " + ligne.precipitation());
        }

        if (mesureMeteoRepository.existsBySourceIdAndDateMesure(source.getId(), ligne.dateMesure())) {
            throw new ConflitMetierException("Mesure déjà importée pour cette source à cette date: " + ligne.dateMesure());
        }

        MesureMeteo mesure = new MesureMeteo();
        mesure.setSourceId(source.getId());
        mesure.setTemperature(ligne.temperature());
        mesure.setHumidite(ligne.humidite());
        mesure.setPrecipitation(ligne.precipitation());
        mesure.setDateMesure(ligne.dateMesure());
        MesureMeteo sauvegardee = mesureMeteoRepository.save(mesure);
        log.info("Mesure météo importée : source={}, date={}, temperature={}", source.getNom(), ligne.dateMesure(), ligne.temperature());
        return sauvegardee;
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
            throw new RequeteInvalideException("Indice de maturité hors plage plausible: " + ligne.indiceMaturite());
        }
        CapteurMaturite capteur = capteurMaturiteRepository.findByNom(ligne.capteurNom())
                .orElseThrow(() -> new RessourceIntrouvableException("Capteur inconnu: " + ligne.capteurNom()));
        Verger verger = vergerRepository.findByNom(ligne.vergerNom())
                .orElseThrow(() -> new RessourceIntrouvableException("Verger inconnu: " + ligne.vergerNom()));

        if (mesureMaturiteRepository.existsByCapteurIdAndDateMesure(capteur.getId(), ligne.dateMesure())) {
            throw new ConflitMetierException("Mesure déjà importée pour ce capteur à cette date: " + ligne.dateMesure());
        }

        MesureMaturite mesure = new MesureMaturite();
        mesure.setCapteurId(capteur.getId());
        mesure.setVergerId(verger.getId());
        mesure.setIndiceMaturite(ligne.indiceMaturite());
        mesure.setDateMesure(ligne.dateMesure());
        MesureMaturite sauvegardee = mesureMaturiteRepository.save(mesure);
        log.info("Mesure de maturité importée : capteur={}, verger={}, indice={}", capteur.getNom(), verger.getNom(), ligne.indiceMaturite());

        if (ligne.indiceMaturite() >= SEUIL_MATURITE_ALERTE
                && !alerteRepository.existsByVergerIdAndTypeAlerteAndStatutAlerteNot(verger.getId(), TypeAlerte.MATURITE, StatutAlerte.TRAITEE)) {
            alerteService.signalerAutomatiquement(verger.getId(), TypeAlerte.MATURITE,
                    "Maturité optimale détectée automatiquement (indice " + ligne.indiceMaturite()
                            + ") par " + capteur.getNom() + ".");
            log.info("Alerte MATURITE auto-générée pour le verger {} (indice {})", verger.getNom(), ligne.indiceMaturite());
        }

        return sauvegardee;
    }

    /** AD07 "Superviser les imports" -- a source's own reading history, newest first. */
    public List<MesureMeteo> historiqueMeteo(String sourceId) {
        return mesureMeteoRepository.findBySourceIdOrderByDateMesureDesc(sourceId);
    }

    public Optional<MesureMeteo> dernierMeteo(String sourceId) {
        return mesureMeteoRepository.findFirstBySourceIdOrderByDateMesureDesc(sourceId);
    }

    /** RC07/RC08 "prioriser les vergers" need the latest maturity reading for a verger, not the raw capteur history. */
    public Optional<MesureMaturite> derniereMaturitePourVerger(String vergerId) {
        return mesureMaturiteRepository.findFirstByVergerIdOrderByDateMesureDesc(vergerId);
    }

    public List<MesureMaturite> historiqueMaturitePourVerger(String vergerId) {
        return mesureMaturiteRepository.findByVergerId(vergerId);
    }

    /** Diagnostic/supervision view: every reading a given capteur has produced, regardless of verger. */
    public List<MesureMaturite> historiqueMaturitePourCapteur(String capteurId) {
        return mesureMaturiteRepository.findByCapteurId(capteurId);
    }
}
