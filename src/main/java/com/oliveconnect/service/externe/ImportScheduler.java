package com.oliveconnect.service.externe;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.oliveconnect.entity.externe.MesureMaturite;
import com.oliveconnect.entity.externe.MesureMeteo;
import com.oliveconnect.exception.ConflitMetierException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ClassPathResource;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.InputStream;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Random;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Simulates the spec's "sources externes ... fichiers ou services
 * fournissant des données JSON/CSV ... chargées automatiquement et
 * périodiquement" (section III.2). Each run, every row goes through
 * ImportService, which applies the conformity checks (AD06.2) before
 * persisting (AD06.1):
 *
 * 1. The bundled JSON fixture files (data/meteo.json, data/maturite.json):
 *    the sources' initial history. Only new rows are saved; rows already
 *    imported by an earlier run are counted, not reported as errors.
 * 2. When app.import.simulation-en-direct is on (the default), one fresh
 *    reading per source, dated now, continuing from that source's last
 *    reading (see SimulateurFluxExterne). Without it the fixtures were the
 *    only data ever, and the feed stopped bringing anything after the first
 *    run. Tests turn it off so their data stays predictable.
 *
 * Runs every app.import.intervalle-ms (default 5 minutes).
 *
 * CSV isn't handled here -- that would need a CSV parsing library (e.g.
 * Apache Commons CSV), which isn't currently a project dependency.
 *
 * Uses the Spring-managed ObjectMapper bean, not `new ObjectMapper()` --
 * Spring Boot's auto-configured instance already has the JavaTimeModule
 * registered, which LocalDateTime deserialization (dateMesure below) needs.
 */
@Slf4j
@Component
public class ImportScheduler {

    private final ImportService importService;
    private final ObjectMapper objectMapper;
    private final boolean simulationEnDirect;
    private final SimulateurFluxExterne simulateur = new SimulateurFluxExterne(new Random());

    public ImportScheduler(ImportService importService, ObjectMapper objectMapper,
                           @Value("${app.import.simulation-en-direct:true}") boolean simulationEnDirect) {
        this.importService = importService;
        this.objectMapper = objectMapper;
        this.simulationEnDirect = simulationEnDirect;
    }

    @Scheduled(fixedRateString = "${app.import.intervalle-ms:300000}", initialDelay = 10 * 1000)
    public void importerMeteo() {
        MesureMeteoImportee[] lignes = lireFixture("data/meteo.json", MesureMeteoImportee[].class);
        Bilan bilan = new Bilan();
        for (MesureMeteoImportee ligne : lignes) {
            bilan.importer(ligne, importService::importerMesureMeteo,
                    () -> "source=" + ligne.sourceNom() + ", date=" + ligne.dateMesure());
        }

        if (simulationEnDirect) {
            // The latest fixture row of each source is the starting point when the source has no reading yet.
            Map<String, MesureMeteoImportee> parSource = new LinkedHashMap<>();
            for (MesureMeteoImportee ligne : lignes) {
                parSource.merge(ligne.sourceNom(), ligne, (a, b) -> b.dateMesure().isAfter(a.dateMesure()) ? b : a);
            }
            for (MesureMeteoImportee depart : parSource.values()) {
                MesureMeteoImportee precedente = importService.derniereMesureMeteo(depart.sourceNom())
                        .map(m -> versLigne(depart.sourceNom(), m))
                        .orElse(depart);
                MesureMeteoImportee nouvelle = simulateur.meteoSuivante(precedente, maintenant());
                bilan.importer(nouvelle, importService::importerMesureMeteo,
                        () -> "source=" + nouvelle.sourceNom() + ", date=" + nouvelle.dateMesure());
            }
        }
        log.info("Import météo terminé: {}", bilan);
    }

    @Scheduled(fixedRateString = "${app.import.intervalle-ms:300000}", initialDelay = 15 * 1000)
    public void importerMaturite() {
        MesureMaturiteImportee[] lignes = lireFixture("data/maturite.json", MesureMaturiteImportee[].class);
        Bilan bilan = new Bilan();
        for (MesureMaturiteImportee ligne : lignes) {
            bilan.importer(ligne, importService::importerMesureMaturite,
                    () -> "capteur=" + ligne.capteurNom() + ", verger=" + ligne.vergerNom() + ", date=" + ligne.dateMesure());
        }

        if (simulationEnDirect) {
            Map<String, MesureMaturiteImportee> parCapteurEtVerger = new LinkedHashMap<>();
            for (MesureMaturiteImportee ligne : lignes) {
                parCapteurEtVerger.merge(ligne.capteurNom() + "\u0000" + ligne.vergerNom(), ligne,
                        (a, b) -> b.dateMesure().isAfter(a.dateMesure()) ? b : a);
            }
            for (MesureMaturiteImportee depart : parCapteurEtVerger.values()) {
                MesureMaturiteImportee precedente = importService.derniereMesureMaturite(depart.capteurNom(), depart.vergerNom())
                        .map(m -> versLigne(depart, m))
                        .orElse(depart);
                MesureMaturiteImportee nouvelle = simulateur.maturiteSuivante(precedente, maintenant());
                bilan.importer(nouvelle, importService::importerMesureMaturite,
                        () -> "capteur=" + nouvelle.capteurNom() + ", verger=" + nouvelle.vergerNom() + ", date=" + nouvelle.dateMesure());
            }
        }
        log.info("Import maturité terminé: {}", bilan);
    }

    /** To the minute: two runs in the same minute (e.g. a restart) collide on the dedup check instead of doubling up. */
    private static LocalDateTime maintenant() {
        return LocalDateTime.now().truncatedTo(ChronoUnit.MINUTES);
    }

    private static MesureMeteoImportee versLigne(String sourceNom, MesureMeteo m) {
        return new MesureMeteoImportee(sourceNom, m.getTemperature(), m.getHumidite(), m.getPrecipitation(), m.getDateMesure());
    }

    private static MesureMaturiteImportee versLigne(MesureMaturiteImportee depart, MesureMaturite m) {
        return new MesureMaturiteImportee(depart.capteurNom(), depart.vergerNom(), m.getIndiceMaturite(), m.getDateMesure());
    }

    private <T> T[] lireFixture(String chemin, Class<T[]> type) {
        try (InputStream in = new ClassPathResource(chemin).getInputStream()) {
            return objectMapper.readValue(in, type);
        } catch (IOException e) {
            throw new IllegalStateException("Impossible de lire le fichier simulé: " + chemin, e);
        }
    }

    /** Per-run counts, for AD07 "Superviser les imports". */
    private static final class Bilan {
        private int importees;
        private int dejaPresentes;
        private int rejetees;

        <T> void importer(T ligne, Consumer<T> import_, Supplier<String> description) {
            try {
                import_.accept(ligne);
                importees++;
            } catch (ConflitMetierException e) {
                // Expected for fixture rows on every run after the first: not an error.
                dejaPresentes++;
            } catch (RuntimeException e) {
                // Added after a review: this used to be a silent no-op, which made AD07
                // "Superviser les imports" unsatisfiable (no trace of a rejected row or why).
                rejetees++;
                log.warn("Mesure rejetée ({}): {}", description.get(), e.getMessage());
            }
        }

        @Override
        public String toString() {
            return importees + " importée(s), " + dejaPresentes + " déjà présente(s), " + rejetees + " rejetée(s)";
        }
    }
}
