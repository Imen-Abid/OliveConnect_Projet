package com.oliveconnect;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.oliveconnect.entity.vergers.Verger;
import com.oliveconnect.service.externe.ImportService;
import com.oliveconnect.service.externe.MesureMaturiteImportee;
import com.oliveconnect.service.utilisateurs.CompteService;
import com.oliveconnect.service.vergers.VergerService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.mongodb.core.geo.GeoJsonPoint;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Permanent HTTP-level coverage for step 22's two new controllers
 * (SourceExterneController, MesureController), written directly as a
 * committed test, same convention as steps 18-21. Relies on
 * SourceExterneSeeder's startup data ("OpenWeather-Sfax",
 * "Capteur-VergerNord", "Systeme-Pressoir-Sfax") rather than re-creating
 * sources through the API, since there's no create endpoint here --
 * provisioning stays seeder-only (see SourceExterneController's class comment).
 */
@SpringBootTest
@AutoConfigureMockMvc
class ExterneControllerTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private CompteService compteService;
    @Autowired private VergerService vergerService;
    @Autowired private ImportService importService;
    @Autowired private ObjectMapper objectMapper;

    @Test
    void sourceExterneEndpointsAreAdministrateurOnlyAndNeverLeakTheApiKey() throws Exception {
        Compte admin = creerCompteEtConnecter("ADMINISTRATEUR", "Admin", "Externe");
        Compte rc = creerCompteEtConnecter("RESPONSABLE_COLLECTE", "RC", "Externe");

        mockMvc.perform(get("/api/sources-externes/meteo").header("Authorization", "Bearer " + rc.token()))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/sources-externes/meteo").header("Authorization", "Bearer " + admin.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.nom == 'OpenWeather-Sfax')]").exists())
                .andExpect(jsonPath("$[0].cleAPI").doesNotExist())
                // Regression: the three kinds share one collection, and these lists used to return all of them.
                .andExpect(jsonPath("$[?(@.type != 'METEO')]").isEmpty());

        mockMvc.perform(get("/api/sources-externes/capteurs").header("Authorization", "Bearer " + admin.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.nom == 'Capteur-VergerNord')]").exists())
                .andExpect(jsonPath("$[?(@.type != 'CAPTEUR_MATURITE')]").isEmpty());

        mockMvc.perform(get("/api/sources-externes/systemes-pressoir").header("Authorization", "Bearer " + admin.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.nom == 'Systeme-Pressoir-Sfax')]").exists())
                .andExpect(jsonPath("$[?(@.type != 'SYSTEME_PRESSOIR')]").isEmpty());
    }

    @Test
    void mesureMeteoIsReadableByAdministrateurAndResponsableCollecteOnly() throws Exception {
        Compte admin = creerCompteEtConnecter("ADMINISTRATEUR", "Admin", "Meteo");
        Compte rc = creerCompteEtConnecter("RESPONSABLE_COLLECTE", "RC", "Meteo");
        Compte chef = creerCompteEtConnecter("CHEF_EQUIPE", "Chef", "Meteo");

        String corpsJson = mockMvc.perform(get("/api/sources-externes/meteo").header("Authorization", "Bearer " + admin.token()))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> sources = objectMapper.readValue(corpsJson, List.class);
        String sourceId = (String) sources.stream().filter(s -> "OpenWeather-Sfax".equals(s.get("nom"))).findFirst().orElseThrow().get("id");

        mockMvc.perform(get("/api/mesures/meteo/source/" + sourceId).header("Authorization", "Bearer " + chef.token()))
                .andExpect(status().isForbidden());
        // ImportScheduler's @Scheduled run seeds at least one reading for this source shortly after startup,
        // so this list isn't guaranteed non-empty at test time -- only that these roles can reach it.
        mockMvc.perform(get("/api/mesures/meteo/source/" + sourceId).header("Authorization", "Bearer " + admin.token()))
                .andExpect(status().isOk());
        // RC07: the ResponsableCollecte exploits the external weather service's data too.
        mockMvc.perform(get("/api/mesures/meteo/source/" + sourceId).header("Authorization", "Bearer " + rc.token()))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/mesures/meteo").header("Authorization", "Bearer " + rc.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.sourceNom == 'OpenWeather-Sfax')]").exists())
                .andExpect(jsonPath("$[0].cleAPI").doesNotExist());
        mockMvc.perform(get("/api/mesures/meteo").header("Authorization", "Bearer " + chef.token()))
                .andExpect(status().isForbidden());
    }

    @Test
    void maturiteParVergerIsResponsableCollecteOnlyAndReturns404WithNoReadingYet() throws Exception {
        Compte rc = creerCompteEtConnecter("RESPONSABLE_COLLECTE", "RC", "Maturite");
        Compte admin = creerCompteEtConnecter("ADMINISTRATEUR", "Admin", "Maturite");
        Verger verger = vergerService.declarerVerger("agri-maturite-" + System.nanoTime(), "Verger Maturite Test " + System.nanoTime(),
                new GeoJsonPoint(10.76, 34.74), 5.0, 1000.0);

        mockMvc.perform(get("/api/mesures/maturite/verger/" + verger.getId() + "/derniere").header("Authorization", "Bearer " + admin.token()))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/mesures/maturite/verger/" + verger.getId() + "/derniere").header("Authorization", "Bearer " + rc.token()))
                .andExpect(status().isNotFound());

        importService.importerMesureMaturite(new MesureMaturiteImportee("Capteur-VergerNord", verger.getNom(), 80.0, LocalDateTime.now()));

        mockMvc.perform(get("/api/mesures/maturite/verger/" + verger.getId() + "/derniere").header("Authorization", "Bearer " + rc.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.indiceMaturite").value(80.0));
        mockMvc.perform(get("/api/mesures/maturite/verger/" + verger.getId()).header("Authorization", "Bearer " + rc.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));
    }

    @Test
    void maturiteParCapteurIsAdministrateurOnly() throws Exception {
        Compte admin = creerCompteEtConnecter("ADMINISTRATEUR", "Admin", "Capteur");
        Compte rc = creerCompteEtConnecter("RESPONSABLE_COLLECTE", "RC", "Capteur");
        Verger verger = vergerService.declarerVerger("agri-capteur-" + System.nanoTime(), "Verger Capteur Test " + System.nanoTime(),
                new GeoJsonPoint(10.76, 34.74), 5.0, 1000.0);
        importService.importerMesureMaturite(new MesureMaturiteImportee("Capteur-VergerNord", verger.getNom(), 70.0, LocalDateTime.now()));

        String corpsJson = mockMvc.perform(get("/api/sources-externes/capteurs").header("Authorization", "Bearer " + admin.token()))
                .andReturn().getResponse().getContentAsString();
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> capteurs = objectMapper.readValue(corpsJson, List.class);
        String capteurId = (String) capteurs.stream().filter(c -> "Capteur-VergerNord".equals(c.get("nom"))).findFirst().orElseThrow().get("id");

        mockMvc.perform(get("/api/mesures/maturite/capteur/" + capteurId).header("Authorization", "Bearer " + rc.token()))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/mesures/maturite/capteur/" + capteurId).header("Authorization", "Bearer " + admin.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.vergerId == '" + verger.getId() + "')]").exists());
    }

    private record Compte(String id, String token) {
    }

    private Compte creerCompteEtConnecter(String role, String nom, String prenom) throws Exception {
        String email = role.toLowerCase() + "-" + System.nanoTime() + "@example.com";
        String motDePasse = "motdepasse123";
        String id = switch (role) {
            case "ADMINISTRATEUR" -> compteService.creerAdministrateur(nom, prenom, email, "20000000", motDePasse).getId();
            case "RESPONSABLE_COLLECTE" -> compteService.creerResponsableCollecte(nom, prenom, email, "20000000", motDePasse).getId();
            case "CHEF_EQUIPE" -> compteService.creerChefEquipe(nom, prenom, email, "20000000", motDePasse, "CHEF-" + System.nanoTime()).getId();
            default -> throw new IllegalArgumentException("Rôle de test non supporté: " + role);
        };

        String reponseJson = mockMvc.perform(post("/api/auth/login").contentType("application/json")
                        .content(objectMapper.writeValueAsString(Map.of("email", email, "motDePasse", motDePasse))))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        @SuppressWarnings("unchecked")
        Map<String, Object> reponse = objectMapper.readValue(reponseJson, Map.class);
        return new Compte(id, (String) reponse.get("token"));
    }
}
