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
 * Permanent HTTP-level coverage for step 18's three new controllers
 * (InscriptionController, CompteController, UtilisateurController), written
 * directly as a committed test from the start -- unlike steps 7-23, there's
 * no scratch-test-then-delete cycle for this step, following the fix-24
 * convention going forward.
 */
@SpringBootTest
@AutoConfigureMockMvc
class UtilisateursControllerTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private CompteService compteService;
    @Autowired private ObjectMapper objectMapper;

    @Test
    void soumettreInscriptionIsPublicAndRejectsADuplicateEmail() throws Exception {
        String email = "inscription-http-" + System.nanoTime() + "@example.com";
        Map<String, String> requete = Map.of(
                "nom", "Ben Salah", "prenom", "Mohamed", "email", email, "telephone", "20111222",
                "motDePasse", "motdepasse123", "adresse", "Sfax", "commentaire", "Nouveau membre");

        // No Authorization header at all -- must still succeed, this is the one public write endpoint besides login.
        mockMvc.perform(post("/api/inscriptions").contentType("application/json")
                        .content(objectMapper.writeValueAsString(requete)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.email").value(email))
                .andExpect(jsonPath("$.statut").value("EN_ATTENTE"))
                .andExpect(jsonPath("$.motDePasse").doesNotExist());

        mockMvc.perform(post("/api/inscriptions").contentType("application/json")
                        .content(objectMapper.writeValueAsString(requete)))
                .andExpect(status().isConflict());
    }

    @Test
    void inscriptionAdminEndpointsAreForbiddenToANonAdministrateur() throws Exception {
        String chefToken = creerCompteEtSeConnecter("CHEF_EQUIPE", "Rejected", "Access");

        mockMvc.perform(get("/api/inscriptions/en-attente").header("Authorization", "Bearer " + chefToken))
                .andExpect(status().isForbidden());
    }

    @Test
    void administrateurCanListAndAccepterAnInscriptionWhichThenLogsIn() throws Exception {
        String adminToken = creerCompteEtSeConnecter("ADMINISTRATEUR", "Admin", "Test");

        String email = "inscription-accept-" + System.nanoTime() + "@example.com";
        Map<String, String> demande = Map.of(
                "nom", "Trabelsi", "prenom", "Sami", "email", email, "telephone", "20333444",
                "motDePasse", "motdepasse456", "adresse", "Sousse", "commentaire", "");
        String corpsJson = mockMvc.perform(post("/api/inscriptions").contentType("application/json")
                        .content(objectMapper.writeValueAsString(demande)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String demandeId = (String) objectMapper.readValue(corpsJson, Map.class).get("id");

        mockMvc.perform(get("/api/inscriptions/en-attente").header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id == '" + demandeId + "')]").exists());

        mockMvc.perform(post("/api/inscriptions/" + demandeId + "/accepter").header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("AGRICULTEUR"))
                .andExpect(jsonPath("$.motDePasse").doesNotExist());

        // The new Agriculteur account must now be able to log in with its ORIGINAL clear password.
        mockMvc.perform(post("/api/auth/login").contentType("application/json")
                        .content(objectMapper.writeValueAsString(Map.of("email", email, "motDePasse", "motdepasse456"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isNotEmpty());

        // A second decision on the same, now-ACCEPTEE demande must be rejected.
        mockMvc.perform(post("/api/inscriptions/" + demandeId + "/refuser").header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isConflict());
    }

    @Test
    void administrateurCanRefuserAnInscription() throws Exception {
        String adminToken = creerCompteEtSeConnecter("ADMINISTRATEUR", "Admin", "Refus");

        String email = "inscription-refus-" + System.nanoTime() + "@example.com";
        Map<String, String> demande = Map.of(
                "nom", "Jlassi", "prenom", "Karim", "email", email, "telephone", "20555666",
                "motDePasse", "motdepasse789", "adresse", "Sfax", "commentaire", "");
        String corpsJson = mockMvc.perform(post("/api/inscriptions").contentType("application/json")
                        .content(objectMapper.writeValueAsString(demande)))
                .andReturn().getResponse().getContentAsString();
        String demandeId = (String) objectMapper.readValue(corpsJson, Map.class).get("id");

        mockMvc.perform(post("/api/inscriptions/" + demandeId + "/refuser").header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.statut").value("REFUSEE"));

        // A refused applicant must not be able to log in -- no account was ever created.
        mockMvc.perform(post("/api/auth/login").contentType("application/json")
                        .content(objectMapper.writeValueAsString(Map.of("email", email, "motDePasse", "motdepasse789"))))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void compteControllerIsAdminOnlyAndNeverLeaksThePasswordHash() throws Exception {
        String chefToken = creerCompteEtSeConnecter("CHEF_EQUIPE", "NotAnAdmin", "User");
        Map<String, String> requeteChefEquipe = Map.of(
                "nom", "Mansour", "prenom", "Ali", "email", "chef-forbidden-" + System.nanoTime() + "@example.com",
                "telephone", "20777888", "motDePasse", "motdepasse123", "matricule", "CHEF-" + System.nanoTime());
        mockMvc.perform(post("/api/comptes/chefs-equipe").header("Authorization", "Bearer " + chefToken)
                        .contentType("application/json").content(objectMapper.writeValueAsString(requeteChefEquipe)))
                .andExpect(status().isForbidden());

        String adminToken = creerCompteEtSeConnecter("ADMINISTRATEUR", "Admin", "Provisioning");
        Map<String, String> requeteResponsable = Map.of(
                "nom", "Haddad", "prenom", "Nadia", "email", "resp-pressoir-" + System.nanoTime() + "@example.com",
                "telephone", "20999000", "motDePasse", "motdepasse123");
        mockMvc.perform(post("/api/comptes/responsables-pressoir").header("Authorization", "Bearer " + adminToken)
                        .contentType("application/json").content(objectMapper.writeValueAsString(requeteResponsable)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.role").value("RESPONSABLE_PRESSOIR"))
                .andExpect(jsonPath("$.motDePasse").doesNotExist());
    }

    @Test
    void moiReturnsAndUpdatesOnlyTheCallersOwnAccountWithoutLeakingThePasswordHash() throws Exception {
        String token = creerCompteEtSeConnecter("RESPONSABLE_COLLECTE", "Original", "Nom");

        mockMvc.perform(get("/api/utilisateurs/moi").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nom").value("Original"))
                .andExpect(jsonPath("$.role").value("RESPONSABLE_COLLECTE"))
                .andExpect(jsonPath("$.motDePasse").doesNotExist());

        mockMvc.perform(put("/api/utilisateurs/moi").header("Authorization", "Bearer " + token)
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(Map.of(
                                "nom", "Modifie", "prenom", "Nom", "telephone", "20123123"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nom").value("Modifie"));
    }

    @Test
    void administrateurCanActivateAndDeactivateAnAccountButAChefEquipeCannot() throws Exception {
        var compte = compteService.creerChefEquipe("Statut", "Test", "statut-" + System.nanoTime() + "@example.com",
                "20444555", "motdepasse123", "CHEF-STATUT-" + System.nanoTime());
        String adminToken = creerCompteEtSeConnecter("ADMINISTRATEUR", "Admin", "Statut");
        String chefToken = creerCompteEtSeConnecter("CHEF_EQUIPE", "Other", "Chef");

        mockMvc.perform(put("/api/utilisateurs/" + compte.getId() + "/desactiver")
                        .header("Authorization", "Bearer " + chefToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(put("/api/utilisateurs/" + compte.getId() + "/desactiver")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.actif").value(false));

        mockMvc.perform(put("/api/utilisateurs/" + compte.getId() + "/activer")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.actif").value(true));
    }

    /** Creates a fresh account of the given role directly via CompteService, logs in, and returns the bearer token. */
    private String creerCompteEtSeConnecter(String role, String nom, String prenom) throws Exception {
        String email = role.toLowerCase() + "-" + System.nanoTime() + "@example.com";
        String motDePasse = "motdepasse123";
        switch (role) {
            case "ADMINISTRATEUR" -> compteService.creerAdministrateur(nom, prenom, email, "20000000", motDePasse);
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
