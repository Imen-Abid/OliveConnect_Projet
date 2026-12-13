package com.oliveconnect;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.oliveconnect.service.utilisateurs.CompteService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

import java.util.Map;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Permanent HTTP-level coverage for step 19's four new controllers
 * (VergerController, DemandeRecolteController, AlerteController,
 * NotificationController), written directly as a committed test, same
 * convention as step 18's UtilisateursControllerTest.
 */
@SpringBootTest
@AutoConfigureMockMvc
class VergersControllerTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private CompteService compteService;
    @Autowired private ObjectMapper objectMapper;

    @Test
    void declarerVergerIsAgriculteurOnlyAndRoundTripsCoordinates() throws Exception {
        String agriToken = seConnecter("AGRICULTEUR", "Agri", "Flow");
        String chefToken = seConnecter("CHEF_EQUIPE", "Chef", "Flow");

        Map<String, Object> requete = Map.of("nom", "Verger Nord", "longitude", 10.76, "latitude", 34.74,
                "superficie", 5.0, "rendementEstime", 1200.0);

        mockMvc.perform(post("/api/vergers").header("Authorization", "Bearer " + chefToken)
                        .contentType("application/json").content(objectMapper.writeValueAsString(requete)))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/vergers").header("Authorization", "Bearer " + agriToken)
                        .contentType("application/json").content(objectMapper.writeValueAsString(requete)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.longitude").value(10.76))
                .andExpect(jsonPath("$.latitude").value(34.74))
                .andExpect(jsonPath("$.statutVerger").value("DISPONIBLE"));
    }

    @Test
    void modifierVergerEnforcesOwnershipAndRechercheIsPublic() throws Exception {
        String proprietaireToken = seConnecter("AGRICULTEUR", "Owner", "Verger");
        String id = declarerVerger(proprietaireToken, "Verger Proprio", 10.70, 34.70);

        String autreAgriToken = seConnecter("AGRICULTEUR", "Autre", "Agri");
        mockMvc.perform(put("/api/vergers/" + id).header("Authorization", "Bearer " + autreAgriToken)
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(Map.of("nom", "Vol", "superficie", 1.0, "rendementEstime", 1.0))))
                .andExpect(status().isForbidden());

        mockMvc.perform(put("/api/vergers/" + id).header("Authorization", "Bearer " + proprietaireToken)
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(Map.of("nom", "Verger Renomme", "superficie", 6.0, "rendementEstime", 1300.0))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nom").value("Verger Renomme"));

        // No Authorization header at all -- the public map search.
        mockMvc.perform(get("/api/vergers/recherche").param("longitude", "10.70").param("latitude", "34.70").param("rayonKm", "50"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id == '" + id + "')]").exists());
    }

    @Test
    void listerParStatutIsResponsableCollecteOnly() throws Exception {
        String agriToken = seConnecter("AGRICULTEUR", "Agri", "Statut");
        String rcToken = seConnecter("RESPONSABLE_COLLECTE", "RC", "Statut");

        mockMvc.perform(get("/api/vergers").param("statut", "DISPONIBLE").header("Authorization", "Bearer " + agriToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/vergers").param("statut", "DISPONIBLE").header("Authorization", "Bearer " + rcToken))
                .andExpect(status().isOk());
    }

    @Test
    void demandeRecolteLifecycleEnforcesOwnershipAndResponsableCollecteDecision() throws Exception {
        String agriToken = seConnecter("AGRICULTEUR", "Agri", "Demande");
        String vergerId = declarerVerger(agriToken, "Verger Demande", 10.76, 34.74);

        String demandeId = declarerDemande(agriToken, vergerId);

        String autreAgriToken = seConnecter("AGRICULTEUR", "Autre", "Demande");
        mockMvc.perform(post("/api/demandes-recolte/" + demandeId + "/annuler").header("Authorization", "Bearer " + autreAgriToken))
                .andExpect(status().isForbidden());

        String rcToken = seConnecter("RESPONSABLE_COLLECTE", "RC", "Demande");
        mockMvc.perform(get("/api/demandes-recolte/en-attente").header("Authorization", "Bearer " + agriToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/demandes-recolte/en-attente").header("Authorization", "Bearer " + rcToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id == '" + demandeId + "')]").exists())
                // The RC sees who and where, not bare ids ("Prénom Nom": seConnecter takes nom, then prénom).
                .andExpect(jsonPath("$[?(@.id == '" + demandeId + "')].vergerNom").value("Verger Demande"))
                .andExpect(jsonPath("$[?(@.id == '" + demandeId + "')].agriculteurNom").value("Demande Agri"));

        mockMvc.perform(post("/api/demandes-recolte/" + demandeId + "/valider").header("Authorization", "Bearer " + rcToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.statutRecolte").value("VALIDEE"));

        // Already decided -- a second decision must be rejected.
        mockMvc.perform(post("/api/demandes-recolte/" + demandeId + "/refuser").header("Authorization", "Bearer " + rcToken))
                .andExpect(status().isConflict());
    }

    @Test
    void alerteSignalementEnforcesOwnershipAndResponsableCollecteTriage() throws Exception {
        String agriToken = seConnecter("AGRICULTEUR", "Agri", "Alerte");
        String vergerId = declarerVerger(agriToken, "Verger Alerte", 10.76, 34.74);

        String autreAgriToken = seConnecter("AGRICULTEUR", "Autre", "Alerte");
        mockMvc.perform(post("/api/alertes/maturite").header("Authorization", "Bearer " + autreAgriToken)
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(Map.of("vergerId", vergerId, "description", "vol"))))
                .andExpect(status().isForbidden());

        String corpsJson = mockMvc.perform(post("/api/alertes/maturite").header("Authorization", "Bearer " + agriToken)
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(Map.of("vergerId", vergerId, "description", "Maturite optimale",
                                "longitude", 10.76, "latitude", 34.74))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.typeAlerte").value("MATURITE"))
                .andExpect(jsonPath("$.statutAlerte").value("NOUVELLE"))
                .andReturn().getResponse().getContentAsString();
        String alerteId = (String) objectMapper.readValue(corpsJson, Map.class).get("id");

        // signalerProbleme rejects MATURITE -- must use the dedicated endpoint above.
        mockMvc.perform(post("/api/alertes/probleme").header("Authorization", "Bearer " + agriToken)
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(Map.of("vergerId", vergerId, "type", "MATURITE", "description", "x"))))
                .andExpect(status().isBadRequest());

        String rcToken = seConnecter("RESPONSABLE_COLLECTE", "RC", "Alerte");
        mockMvc.perform(get("/api/alertes/verger/" + vergerId).header("Authorization", "Bearer " + agriToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/alertes/verger/" + vergerId).header("Authorization", "Bearer " + rcToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id == '" + alerteId + "')]").exists());

        mockMvc.perform(post("/api/alertes/" + alerteId + "/prendre-en-charge").header("Authorization", "Bearer " + rcToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.statutAlerte").value("EN_COURS"));
        mockMvc.perform(post("/api/alertes/" + alerteId + "/cloturer").header("Authorization", "Bearer " + rcToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.statutAlerte").value("TRAITEE"));
    }

    @Test
    void notificationsAreScopedToTheirOwnerIncludingMarkAsRead() throws Exception {
        String agriToken = seConnecter("AGRICULTEUR", "Agri", "Notif");
        String vergerId = declarerVerger(agriToken, "Verger Notif", 10.76, 34.74);
        String demandeId = declarerDemande(agriToken, vergerId);

        String rcToken = seConnecter("RESPONSABLE_COLLECTE", "RC", "Notif");
        mockMvc.perform(post("/api/demandes-recolte/" + demandeId + "/valider").header("Authorization", "Bearer " + rcToken))
                .andExpect(status().isOk());

        String corpsJson = mockMvc.perform(get("/api/notifications/moi/non-lues").header("Authorization", "Bearer " + agriToken))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        var notifications = objectMapper.readValue(corpsJson, java.util.List.class);
        assertFalseEmpty(notifications);
        @SuppressWarnings("unchecked")
        String notificationId = (String) ((Map<String, Object>) notifications.get(0)).get("id");

        String autreAgriToken = seConnecter("AGRICULTEUR", "Autre", "Notif");
        mockMvc.perform(put("/api/notifications/" + notificationId + "/lue").header("Authorization", "Bearer " + autreAgriToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(put("/api/notifications/" + notificationId + "/lue").header("Authorization", "Bearer " + agriToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.lu").value(true));

        mockMvc.perform(get("/api/notifications/moi/non-lues/compte").header("Authorization", "Bearer " + agriToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nonLues").value(0));
    }

    private void assertFalseEmpty(java.util.List<?> list) {
        if (list.isEmpty()) {
            throw new AssertionError("expected at least one unread notification");
        }
    }

    private String declarerVerger(String agriToken, String nom, double longitude, double latitude) throws Exception {
        String corpsJson = mockMvc.perform(post("/api/vergers").header("Authorization", "Bearer " + agriToken)
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(Map.of("nom", nom, "longitude", longitude, "latitude", latitude,
                                "superficie", 5.0, "rendementEstime", 1000.0))))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return (String) objectMapper.readValue(corpsJson, Map.class).get("id");
    }

    private String declarerDemande(String agriToken, String vergerId) throws Exception {
        String corpsJson = mockMvc.perform(post("/api/demandes-recolte").header("Authorization", "Bearer " + agriToken)
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(Map.of("vergerId", vergerId, "dateSouhaitee", "2026-12-15",
                                "quantiteEstimee", 500.0, "typeRecolte", "PLANIFIEE", "commentaire", "test"))))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return (String) objectMapper.readValue(corpsJson, Map.class).get("id");
    }

    /** Creates a fresh account of the given role directly via CompteService, logs in, and returns the bearer token. */
    private String seConnecter(String role, String nom, String prenom) throws Exception {
        String email = role.toLowerCase() + "-" + System.nanoTime() + "@example.com";
        String motDePasse = "motdepasse123";
        switch (role) {
            case "AGRICULTEUR" -> compteService.creerAgriculteur(nom, prenom, email, "20000000", motDePasse, null, "Sfax");
            case "CHEF_EQUIPE" -> compteService.creerChefEquipe(nom, prenom, email, "20000000", motDePasse, "CHEF-" + System.nanoTime());
            case "RESPONSABLE_COLLECTE" -> compteService.creerResponsableCollecte(nom, prenom, email, "20000000", motDePasse);
            default -> throw new IllegalArgumentException("Rôle de test non supporté: " + role);
        }

        String reponseJson = mockMvc.perform(post("/api/auth/login").contentType("application/json")
                        .content(objectMapper.writeValueAsString(Map.of("email", email, "motDePasse", motDePasse))))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        @SuppressWarnings("unchecked")
        Map<String, Object> reponse = objectMapper.readValue(reponseJson, Map.class);
        return (String) reponse.get("token");
    }
}
