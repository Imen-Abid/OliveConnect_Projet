package com.oliveconnect;

import com.oliveconnect.service.externe.MesureMaturiteImportee;
import com.oliveconnect.service.externe.MesureMeteoImportee;
import com.oliveconnect.service.externe.SimulateurFluxExterne;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

/** Pure unit test, no Spring context: the simulator only depends on the random source it is given. */
class SimulateurFluxExterneTest {

    private static final LocalDateTime DEBUT = LocalDateTime.of(2026, 11, 18, 12, 0);

    @Test
    void meteoStaysPlausibleOverAVeryLongRun() {
        SimulateurFluxExterne simulateur = new SimulateurFluxExterne(new Random(1));
        MesureMeteoImportee mesure = new MesureMeteoImportee("Source", 24.5, 60.0, 0.0, DEBUT);
        for (int i = 1; i <= 50_000; i++) {
            mesure = simulateur.meteoSuivante(mesure, DEBUT.plusMinutes(5L * i));
            // Well inside ImportService's conformity limits (-20..55 °C, 0..100 %, >= 0 mm).
            assertTrue(mesure.temperature() >= 0 && mesure.temperature() <= 42, "température " + mesure.temperature());
            assertTrue(mesure.humidite() >= 15 && mesure.humidite() <= 100, "humidité " + mesure.humidite());
            assertTrue(mesure.precipitation() >= 0 && mesure.precipitation() <= 6, "précipitation " + mesure.precipitation());
            assertEquals("Source", mesure.sourceNom());
            assertEquals(DEBUT.plusMinutes(5L * i), mesure.dateMesure());
        }
    }

    @Test
    void meteoChangesGraduallyFromOneReadingToTheNext() {
        SimulateurFluxExterne simulateur = new SimulateurFluxExterne(new Random(2));
        MesureMeteoImportee precedente = new MesureMeteoImportee("Source", 24.5, 60.0, 0.0, DEBUT);
        for (int i = 0; i < 1_000; i++) {
            MesureMeteoImportee suivante = simulateur.meteoSuivante(precedente, DEBUT);
            assertTrue(Math.abs(suivante.temperature() - precedente.temperature()) <= 0.85);
            assertTrue(Math.abs(suivante.humidite() - precedente.humidite()) <= 3.05);
            precedente = suivante;
        }
    }

    @Test
    void maturiteStaysWithin0And100AndRipensOverTime() {
        SimulateurFluxExterne simulateur = new SimulateurFluxExterne(new Random(3));
        MesureMaturiteImportee mesure = new MesureMaturiteImportee("Capteur", "Verger", 40.0, DEBUT);
        for (int i = 0; i < 1_000; i++) {
            mesure = simulateur.maturiteSuivante(mesure, DEBUT);
            assertTrue(mesure.indiceMaturite() >= 0 && mesure.indiceMaturite() <= 100, "indice " + mesure.indiceMaturite());
        }
        assertTrue(mesure.indiceMaturite() > 40.0, "olives must ripen on average, got " + mesure.indiceMaturite());

        MesureMaturiteImportee mure = new MesureMaturiteImportee("Capteur", "Verger", 100.0, DEBUT);
        for (int i = 0; i < 1_000; i++) {
            mure = simulateur.maturiteSuivante(mure, DEBUT);
            assertTrue(mure.indiceMaturite() <= 100);
        }
    }

    @Test
    void sameSeedGivesTheSameSequence() {
        SimulateurFluxExterne a = new SimulateurFluxExterne(new Random(42));
        SimulateurFluxExterne b = new SimulateurFluxExterne(new Random(42));
        MesureMeteoImportee depart = new MesureMeteoImportee("Source", 20.0, 50.0, 0.0, DEBUT);
        assertEquals(a.meteoSuivante(depart, DEBUT), b.meteoSuivante(depart, DEBUT));
    }
}
