package com.oliveconnect.service.externe;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

/**
 * Seeds the simulated external sources at startup, idempotently -- same
 * pattern as RoleSeeder (step 12). Without this, ImportService's
 * findByNom(...) lookups would always fail with "source inconnue" on a
 * fresh database, since nothing would have ever created them.
 */
@Component
public class SourceExterneSeeder implements ApplicationRunner {

    private final SourceExterneService sourceExterneService;

    public SourceExterneSeeder(SourceExterneService sourceExterneService) {
        this.sourceExterneService = sourceExterneService;
    }

    @Override
    public void run(ApplicationArguments args) {
        sourceExterneService.creerServiceMeteoSiAbsent("OpenWeather-Sfax", "https://api.example.com/sfax", "SIMULATED_KEY");
        sourceExterneService.creerCapteurSiAbsent("Capteur-VergerNord", "Verger Nord");
        sourceExterneService.creerSystemePressoirSiAbsent("Systeme-Pressoir-Sfax", "Route de Tunis, Sfax");
    }
}
