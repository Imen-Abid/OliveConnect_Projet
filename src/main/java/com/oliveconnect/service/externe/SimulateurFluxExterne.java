package com.oliveconnect.service.externe;

import java.time.LocalDateTime;
import java.util.random.RandomGenerator;

/**
 * Produces the next reading of a simulated external source from its previous
 * one, so the feed keeps bringing new data instead of re-sending the same
 * fixture rows forever. Each value moves a little from the last one (a random
 * walk) and stays in a plausible range, well inside ImportService's
 * conformity limits: the simulated rows go through the same checks as any
 * imported data.
 *
 * Plain class, not a Spring bean: the random source is passed in, so a test
 * can use a seeded one and get the same sequence every run.
 */
public class SimulateurFluxExterne {

    private final RandomGenerator alea;

    public SimulateurFluxExterne(RandomGenerator alea) {
        this.alea = alea;
    }

    /** Weather in Sfax: mild temperature drift, humidity drift, rain on about one reading in five. */
    public MesureMeteoImportee meteoSuivante(MesureMeteoImportee precedente, LocalDateTime dateMesure) {
        double temperature = borner(precedente.temperature() + entre(-0.8, 0.8), 0, 42);
        double humidite = borner(precedente.humidite() + entre(-3, 3), 15, 100);
        double precipitation = alea.nextDouble() < 0.8 ? 0.0 : entre(0.2, 6);
        return new MesureMeteoImportee(precedente.sourceNom(), arrondir(temperature), arrondir(humidite),
                arrondir(precipitation), dateMesure);
    }

    /**
     * Ripeness only creeps upward on average (olives don't un-ripen), with a
     * little sensor noise, and never leaves 0..100.
     */
    public MesureMaturiteImportee maturiteSuivante(MesureMaturiteImportee precedente, LocalDateTime dateMesure) {
        double indice = borner(precedente.indiceMaturite() + entre(-0.3, 0.4), 0, 100);
        return new MesureMaturiteImportee(precedente.capteurNom(), precedente.vergerNom(), arrondir(indice), dateMesure);
    }

    private double entre(double min, double max) {
        return alea.nextDouble(min, max);
    }

    private static double borner(double valeur, double min, double max) {
        return Math.max(min, Math.min(max, valeur));
    }

    private static double arrondir(double valeur) {
        return Math.round(valeur * 10) / 10.0;
    }
}
