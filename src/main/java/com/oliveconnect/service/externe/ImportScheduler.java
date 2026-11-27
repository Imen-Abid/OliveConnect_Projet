package com.oliveconnect.service.externe;

import com.fasterxml.jackson.databind.ObjectMapper;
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
        for (MesureMeteoImportee ligne : lireFixture("data/meteo.json", MesureMeteoImportee[].class)) {
            try {
                importService.importerMesureMeteo(ligne);
            } catch (RuntimeException e) {
                // Non-conforme ou déjà importée : ignorée pour cette exécution. Un vrai
                // suivi d'erreurs d'import (AD07 "Superviser les imports") est laissé à
                // une étape future -- voir le commentaire de classe d'ImportService.
            }
        }
    }

    @Scheduled(fixedRate = 5 * 60 * 1000, initialDelay = 15 * 1000)
    public void importerMaturite() {
        for (MesureMaturiteImportee ligne : lireFixture("data/maturite.json", MesureMaturiteImportee[].class)) {
            try {
                importService.importerMesureMaturite(ligne);
            } catch (RuntimeException e) {
                // Idem.
            }
        }
    }

    private <T> T[] lireFixture(String chemin, Class<T[]> type) {
        try (InputStream in = new ClassPathResource(chemin).getInputStream()) {
            return objectMapper.readValue(in, type);
        } catch (IOException e) {
            throw new IllegalStateException("Impossible de lire le fichier simulé: " + chemin, e);
        }
    }
}
