package com.oliveconnect;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.oliveconnect.entity.planification.Tournee;
import com.oliveconnect.repository.planification.TourneeRepository;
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
 * Permanent HTTP-level coverage for step 21's two new controllers
 * (PressoirController, ReceptionController), written directly as a
 * committed test, same convention as steps 18-20.
 */
@SpringBootTest
@AutoConfigureMockMvc
class PressoirsControllerTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private CompteService compteService;
    @Autowired private TourneeRepository tourneeRepository;
    @Autowired private ObjectMapper objectMapper;

    @Test
    void creerPressoirIsAdministrateurOnlyAndAssignsTheGivenResponsable() throws Exception {
        Compte responsable = creerCompteEtConnecter("RESPONSABLE_PRESSOIR", "Resp", "Creer");
        Compte admin = creerCompteEtConnecter("ADMINISTRATEUR", "Admin", "Creer");

        Map<String, Object> requete = Map.of("nom", "Pressoir Nord", "location", "Sfax", "adresse", "1 rue Test",
                "capaciteTotale", 5000.0, "responsableId", responsable.id());

        mockMvc.perform(post("/api/pressoirs").header("Authorization", "Bearer " + responsable.token())
                        .contentType("application/json").content(objectMapper.writeValueAsString(requete)))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/pressoirs").header("Authorization", "Bearer " + admin.token())
                        .contentType("application/json").content(objectMapper.writeValueAsString(requete)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.responsableId").value(responsable.id()))
                .andExpect(jsonPath("$.statutPressoir").value("DISPONIBLE"));

        mockMvc.perform(get("/api/pressoirs/moi").header("Authorization", "Bearer " + responsable.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nom").value("Pressoir Nord"));
    }

    @Test
    void monPressoirReturns404WhenNoPressoirIsAssignedYet() throws Exception {
        Compte sansPressoir = creerCompteEtConnecter("RESPONSABLE_PRESSOIR", "Sans", "Pressoir");

        mockMvc.perform(get("/api/pressoirs/moi").header("Authorization", "Bearer " + sansPressoir.token()))
                .andExpect(status().isNotFound());
    }

    @Test
    void actualiserCapaciteEnforcesOwnershipAndListerParStatutIsResponsableCollecteOnly() throws Exception {
        Compte proprietaire = creerCompteEtConnecter("RESPONSABLE_PRESSOIR", "Proprio", "Capacite");
        Compte admin = creerCompteEtConnecter("ADMINISTRATEUR", "Admin", "Capacite");
        String pressoirId = creerPressoir(admin.token(), "Pressoir Capacite", proprietaire.id());

        Compte autreResponsable = creerCompteEtConnecter("RESPONSABLE_PRESSOIR", "Autre", "Capacite");
        mockMvc.perform(put("/api/pressoirs/" + pressoirId + "/capacite").header("Authorization", "Bearer " + autreResponsable.token())
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(Map.of("nouvelleCapaciteTotale", 6000.0, "nouveauStatut", "OCCUPE"))))
                .andExpect(status().isForbidden());

        mockMvc.perform(put("/api/pressoirs/" + pressoirId + "/capacite").header("Authorization", "Bearer " + proprietaire.token())
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(Map.of("nouvelleCapaciteTotale", 6000.0, "nouveauStatut", "OCCUPE"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.statutPressoir").value("OCCUPE"));

        Compte rc = creerCompteEtConnecter("RESPONSABLE_COLLECTE", "RC", "Capacite");
        mockMvc.perform(get("/api/pressoirs").param("statut", "OCCUPE").header("Authorization", "Bearer " + proprietaire.token()))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/pressoirs").param("statut", "OCCUPE").header("Authorization", "Bearer " + rc.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id == '" + pressoirId + "')]").exists());
    }

    @Test
    void receptionLifecycleEnforcesOwnershipAtEveryStepIncludingAjouterPesee() throws Exception {
        Compte proprietaire = creerCompteEtConnecter("RESPONSABLE_PRESSOIR", "Proprio", "Recep");
        Compte admin = creerCompteEtConnecter("ADMINISTRATEUR", "Admin", "Recep");
        String pressoirId = creerPressoir(admin.token(), "Pressoir Recep", proprietaire.id());
        Tournee terminee = new Tournee();
        terminee.setStatutTournee(com.oliveconnect.entity.enums.StatutTournee.TERMINEE);
        String tourneeId = tourneeRepository.save(terminee).getId();

        Compte autreResponsable = creerCompteEtConnecter("RESPONSABLE_PRESSOIR", "Autre", "Recep");
        Map<String, Object> requeteConfirmer = Map.of("pressoirId", pressoirId, "tourneeId", tourneeId,
                "poidsBrut", 100.0, "poidsNet", 95.0, "qualiteGlobale", "BONNE",
                "tauxOlivesAbimees", 2.0, "tauxImpuretes", 1.0, "indiceMaturite", 50.0, "observation", "ok");

        mockMvc.perform(post("/api/receptions").header("Authorization", "Bearer " + autreResponsable.token())
                        .contentType("application/json").content(objectMapper.writeValueAsString(requeteConfirmer)))
                .andExpect(status().isForbidden());

        String corpsJson = mockMvc.perform(post("/api/receptions").header("Authorization", "Bearer " + proprietaire.token())
                        .contentType("application/json").content(objectMapper.writeValueAsString(requeteConfirmer)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.statutReception").value("CONFIRMEE"))
                .andReturn().getResponse().getContentAsString();
        String receptionId = (String) objectMapper.readValue(corpsJson, Map.class).get("id");

        // A second confirmation for the same tournee must be rejected.
        mockMvc.perform(post("/api/receptions").header("Authorization", "Bearer " + proprietaire.token())
                        .contentType("application/json").content(objectMapper.writeValueAsString(requeteConfirmer)))
                .andExpect(status().isConflict());

        // ajouterPesee's ownership check (closed in this step) -- another responsable can't weigh this reception.
        mockMvc.perform(post("/api/receptions/" + receptionId + "/pesees").header("Authorization", "Bearer " + autreResponsable.token())
                        .contentType("application/json").content(objectMapper.writeValueAsString(Map.of("poidsBrut", 10.0, "poidsNet", 9.0))))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/receptions/" + receptionId + "/pesees").header("Authorization", "Bearer " + proprietaire.token())
                        .contentType("application/json").content(objectMapper.writeValueAsString(Map.of("poidsBrut", 10.0, "poidsNet", 9.0))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.poidsBrut").value(110.0))
                .andExpect(jsonPath("$.pesees.length()").value(2));

        mockMvc.perform(put("/api/receptions/" + receptionId + "/qualite").header("Authorization", "Bearer " + autreResponsable.token())
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(Map.of("qualiteGlobale", "MOYENNE", "tauxOlivesAbimees", 0.0, "tauxImpuretes", 0.0))))
                .andExpect(status().isForbidden());

        // monHistorique/mesPerformances are scoped to the caller's OWN pressoir, not an arbitrary id.
        mockMvc.perform(get("/api/receptions/moi/historique").header("Authorization", "Bearer " + proprietaire.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id == '" + receptionId + "')]").exists());
        mockMvc.perform(get("/api/receptions/moi/performances").header("Authorization", "Bearer " + proprietaire.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nombreReceptions").value(1));
        mockMvc.perform(get("/api/receptions/moi/historique").header("Authorization", "Bearer " + autreResponsable.token()))
                .andExpect(status().isNotFound());

        mockMvc.perform(post("/api/receptions/" + receptionId + "/refuser").header("Authorization", "Bearer " + autreResponsable.token()))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/receptions/" + receptionId + "/refuser").header("Authorization", "Bearer " + proprietaire.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.statutReception").value("REFUSEE"));

        mockMvc.perform(get("/api/receptions").param("statut", "REFUSEE").header("Authorization", "Bearer " + proprietaire.token()))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/receptions").param("statut", "REFUSEE").header("Authorization", "Bearer " + admin.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id == '" + receptionId + "')]").exists());
    }

    private String creerPressoir(String adminToken, String nom, String responsableId) throws Exception {
        Map<String, Object> requete = Map.of("nom", nom, "location", "Sfax", "adresse", "1 rue Test",
                "capaciteTotale", 5000.0, "responsableId", responsableId);
        String corpsJson = mockMvc.perform(post("/api/pressoirs").header("Authorization", "Bearer " + adminToken)
                        .contentType("application/json").content(objectMapper.writeValueAsString(requete)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return (String) objectMapper.readValue(corpsJson, Map.class).get("id");
    }

    private record Compte(String id, String token) {
    }

    private Compte creerCompteEtConnecter(String role, String nom, String prenom) throws Exception {
        String email = role.toLowerCase() + "-" + System.nanoTime() + "@example.com";
        String motDePasse = "motdepasse123";
        String id = switch (role) {
            case "RESPONSABLE_PRESSOIR" -> compteService.creerResponsablePressoir(nom, prenom, email, "20000000", motDePasse).getId();
            case "RESPONSABLE_COLLECTE" -> compteService.creerResponsableCollecte(nom, prenom, email, "20000000", motDePasse).getId();
            case "ADMINISTRATEUR" -> compteService.creerAdministrateur(nom, prenom, email, "20000000", motDePasse).getId();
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
