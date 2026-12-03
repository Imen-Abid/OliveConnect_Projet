package com.oliveconnect.service.externe;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.ClassPathResource;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.InputStream;

/**
 * Simulates the spec's "sources externes ... fichiers ou services
 * fournissant des données JSON/CSV ... chargées automatiquement et
 * périodiquement" (section III.2): periodically re-reads bundled JSON
 * fixture files and feeds each row through ImportService, which applies
 * the conformity checks (AD06.2) before persisting (AD06.1).
 *
 * CSV isn't handled here -- that would need a CSV parsing library (e.g.
 * Apache Commons CSV), which isn't currently a project dependency; adding
 * one wasn't part of this step's scope.
 *
 * Uses the Spring-managed ObjectMapper bean, not `new ObjectMapper()` --
 * Spring Boot's auto-configured instance already has the JavaTimeModule
 * registered, which LocalDateTime deserialization (dateMesure below) needs;
 * a manually constructed one wouldn't have it and would fail at runtime.
 */
@Slf4j
@Component
public class ImportScheduler {

    private final ImportService importService;
    private final ObjectMapper objectMapper;

    public ImportScheduler(ImportService importService, ObjectMapper objectMapper) {
        this.importService = importService;
        this.objectMapper = objectMapper;
    }

    @Scheduled(fixedRate = 5 * 60 * 1000, initialDelay = 10 * 1000)
    public void importerMeteo() {
        MesureMeteoImportee[] lignes = lireFixture("data/meteo.json", MesureMeteoImportee[].class);
        int importees = 0;
        for (MesureMeteoImportee ligne : lignes) {
            try {
                importService.importerMesureMeteo(ligne);
                importees++;
            } catch (RuntimeException e) {
                // Added after a review: this used to be a silent no-op, which made
                // AD07 "Superviser les imports" unsatisfiable even at the most basic
                // level (there was no trace anywhere of a rejected row or why).
                log.warn("Mesure météo rejetée (source={}, date={}): {}", ligne.sourceNom(), ligne.dateMesure(), e.getMessage());
            }
        }
        log.info("Import météo terminé: {}/{} lignes importées", importees, lignes.length);
    }

    @Scheduled(fixedRate = 5 * 60 * 1000, initialDelay = 15 * 1000)
    public void importerMaturite() {
        MesureMaturiteImportee[] lignes = lireFixture("data/maturite.json", MesureMaturiteImportee[].class);
        int importees = 0;
        for (MesureMaturiteImportee ligne : lignes) {
            try {
                importService.importerMesureMaturite(ligne);
                importees++;
            } catch (RuntimeException e) {
                log.warn("Mesure de maturité rejetée (capteur={}, verger={}, date={}): {}",
                        ligne.capteurNom(), ligne.vergerNom(), ligne.dateMesure(), e.getMessage());
            }
        }
        log.info("Import maturité terminé: {}/{} lignes importées", importees, lignes.length);
    }

    private <T> T[] lireFixture(String chemin, Class<T[]> type) {
        try (InputStream in = new ClassPathResource(chemin).getInputStream()) {
            return objectMapper.readValue(in, type);
        } catch (IOException e) {
            throw new IllegalStateException("Impossible de lire le fichier simulé: " + chemin, e);
        }
    }
}
