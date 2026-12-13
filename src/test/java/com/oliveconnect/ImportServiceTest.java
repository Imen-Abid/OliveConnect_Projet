package com.oliveconnect;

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
import com.oliveconnect.repository.vergers.AlerteRepository;
import com.oliveconnect.service.externe.ImportScheduler;
import com.oliveconnect.service.externe.ImportService;
import com.oliveconnect.service.externe.MesureMaturiteImportee;
import com.oliveconnect.service.externe.MesureMeteoImportee;
import com.oliveconnect.service.externe.SourceExterneService;
import com.oliveconnect.service.vergers.VergerService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.oliveconnect.repository.externe.MesureMeteoRepository;
import java.time.temporal.ChronoUnit;
import org.springframework.data.mongodb.core.geo.GeoJsonPoint;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Permanent regression coverage for step 16's import/conformity logic,
 * updated for the fix round: every assertion now expects the new custom
 * exceptions (RequeteInvalideException/RessourceIntrouvableException/
 * ConflitMetierException) instead of the old bare JDK ones, and the
 * dedup checks now go through the exists-by-... repository methods added
 * after the N+1/unbounded-scan review rather than loading full histories.
 */
@SpringBootTest
class ImportServiceTest {

    @Autowired private ImportService importService;
    @Autowired private SourceExterneService sourceExterneService;
    @Autowired private VergerService vergerService;
    @Autowired private AlerteRepository alerteRepository;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private MesureMeteoRepository mesureMeteoRepository;

    @Test
    void importerMesureMeteoRejectsImplausibleValuesWithRequeteInvalideException() {
        ServiceMeteo source = sourceExterneService.creerServiceMeteoSiAbsent("Meteo-Test-" + System.nanoTime(), "http://x", "cle");

        assertThrows(RequeteInvalideException.class, () -> importService.importerMesureMeteo(
                new MesureMeteoImportee(source.getNom(), 90.0, 50.0, 1.0, LocalDateTime.now())));
        assertThrows(RequeteInvalideException.class, () -> importService.importerMesureMeteo(
                new MesureMeteoImportee(source.getNom(), 20.0, 150.0, 1.0, LocalDateTime.now())));
        assertThrows(RequeteInvalideException.class, () -> importService.importerMesureMeteo(
                new MesureMeteoImportee(source.getNom(), 20.0, 50.0, -5.0, LocalDateTime.now())));
    }

    @Test
    void importerMesureMeteoRejectsAnUnknownSourceWithRessourceIntrouvableException() {
        assertThrows(RessourceIntrouvableException.class, () -> importService.importerMesureMeteo(
                new MesureMeteoImportee("source-inconnue-" + System.nanoTime(), 20.0, 50.0, 1.0, LocalDateTime.now())));
    }

    @Test
    void importerMesureMeteoRejectsADuplicateForTheSameSourceAndDateWithConflitMetierException() {
        ServiceMeteo source = sourceExterneService.creerServiceMeteoSiAbsent("Meteo-Dup-" + System.nanoTime(), "http://x", "cle");
        LocalDateTime dateMesure = LocalDateTime.now();

        MesureMeteo premiere = importService.importerMesureMeteo(
                new MesureMeteoImportee(source.getNom(), 22.0, 45.0, 0.0, dateMesure));
        assertNotNull(premiere.getId());

        assertThrows(ConflitMetierException.class, () -> importService.importerMesureMeteo(
                new MesureMeteoImportee(source.getNom(), 23.0, 46.0, 0.0, dateMesure)));
    }

    @Test
    void importerMesureMaturiteAboveThresholdAutoGeneratesAnAlerteOnceNotRepeatedly() {
        CapteurMaturite capteur = sourceExterneService.creerCapteurSiAbsent("Capteur-Test-" + System.nanoTime(), "Sfax");
        Verger verger = vergerService.declarerVerger("agri-import-" + System.nanoTime(), "Verger Import-" + System.nanoTime(),
                new GeoJsonPoint(10.76, 34.74), 5.0, 1000.0);

        MesureMaturite premiere = importService.importerMesureMaturite(
                new MesureMaturiteImportee(capteur.getNom(), verger.getNom(), 90.0, LocalDateTime.now().minusHours(2)));
        assertNotNull(premiere.getId());

        boolean alerteOuverte = alerteRepository.existsByVergerIdAndTypeAlerteAndStatutAlerteNot(
                verger.getId(), TypeAlerte.MATURITE, StatutAlerte.TRAITEE);
        assertTrue(alerteOuverte, "an open MATURITE alerte must have been auto-generated for this verger");

        // A later high reading for the SAME verger, while that alerte is still open, must NOT spawn a second one.
        importService.importerMesureMaturite(
                new MesureMaturiteImportee(capteur.getNom(), verger.getNom(), 95.0, LocalDateTime.now().minusHours(1)));
        long nombreAlertesMaturite = alerteRepository.findByVergerId(verger.getId()).stream()
                .filter(alerte -> alerte.getTypeAlerte() == TypeAlerte.MATURITE)
                .count();
        assertEquals(1, nombreAlertesMaturite, "a periodic re-import above threshold must not spam a new alerte each run");
    }

    @Test
    void importerMesureMaturiteRejectsAnImplausibleIndiceWithRequeteInvalideException() {
        CapteurMaturite capteur = sourceExterneService.creerCapteurSiAbsent("Capteur-Bad-" + System.nanoTime(), "Sousse");
        Verger verger = vergerService.declarerVerger("agri-bad-" + System.nanoTime(), "Verger Bad-" + System.nanoTime(),
                new GeoJsonPoint(10.76, 34.74), 5.0, 1000.0);

        assertThrows(RequeteInvalideException.class, () -> importService.importerMesureMaturite(
                new MesureMaturiteImportee(capteur.getNom(), verger.getNom(), 150.0, LocalDateTime.now())));
    }

    @Test
    void importerMesureMaturiteRejectsAnUnknownCapteurOrVergerWithRessourceIntrouvableException() {
        Verger verger = vergerService.declarerVerger("agri-unk-" + System.nanoTime(), "Verger Unk-" + System.nanoTime(),
                new GeoJsonPoint(10.76, 34.74), 5.0, 1000.0);
        assertThrows(RessourceIntrouvableException.class, () -> importService.importerMesureMaturite(
                new MesureMaturiteImportee("capteur-inconnu-" + System.nanoTime(), verger.getNom(), 50.0, LocalDateTime.now())));

        CapteurMaturite capteur = sourceExterneService.creerCapteurSiAbsent("Capteur-Ok-" + System.nanoTime(), "Sfax");
        assertThrows(RessourceIntrouvableException.class, () -> importService.importerMesureMaturite(
                new MesureMaturiteImportee(capteur.getNom(), "verger-inconnu-" + System.nanoTime(), 50.0, LocalDateTime.now())));
    }

    @Test
    void importerMesureMaturiteRejectsAnAmbiguousVergerNameInsteadOfCrashingOrGuessing() {
        // Verger names aren't unique: two agriculteurs can each own one with the same name.
        CapteurMaturite capteur = sourceExterneService.creerCapteurSiAbsent("Capteur-Ambigu-" + System.nanoTime(), "Sfax");
        String nomPartage = "Verger Ambigu-" + System.nanoTime();
        vergerService.declarerVerger("agri-a-" + System.nanoTime(), nomPartage, new GeoJsonPoint(10.76, 34.74), 5.0, 1000.0);
        vergerService.declarerVerger("agri-b-" + System.nanoTime(), nomPartage, new GeoJsonPoint(10.77, 34.75), 5.0, 1000.0);

        RequeteInvalideException erreur = assertThrows(RequeteInvalideException.class, () -> importService.importerMesureMaturite(
                new MesureMaturiteImportee(capteur.getNom(), nomPartage, 50.0, LocalDateTime.now())));
        assertTrue(erreur.getMessage().contains("ambigu"), erreur.getMessage());
    }

    @Test
    void eachRunOfTheLiveSimulationAddsAFreshReadingContinuingFromTheLastOne() {
        // Live simulation is off for the scheduled bean in tests; build one with it on.
        ImportScheduler scheduler = new ImportScheduler(importService, objectMapper, true);

        LocalDateTime avantRun = LocalDateTime.now().truncatedTo(ChronoUnit.MINUTES);
        scheduler.importerMeteo();
        LocalDateTime apresRun = LocalDateTime.now().truncatedTo(ChronoUnit.MINUTES);

        MesureMeteo derniere = importService.derniereMesureMeteo("OpenWeather-Sfax").orElseThrow();
        assertTrue(!derniere.getDateMesure().isBefore(avantRun) && !derniere.getDateMesure().isAfter(apresRun),
                "the live reading is dated now, to the minute: " + derniere.getDateMesure());
        assertTrue(derniere.getTemperature() >= 0 && derniere.getTemperature() <= 42);

        // A second run in the same minute must not create a duplicate (skipped if the minute just ticked over).
        long avant = mesureMeteoRepository.count();
        LocalDateTime minute = LocalDateTime.now().truncatedTo(ChronoUnit.MINUTES);
        scheduler.importerMeteo();
        if (minute.equals(LocalDateTime.now().truncatedTo(ChronoUnit.MINUTES))) {
            assertEquals(avant, mesureMeteoRepository.count());
        }
    }
}
