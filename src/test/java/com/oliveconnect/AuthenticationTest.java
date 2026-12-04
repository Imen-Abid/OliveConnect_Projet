package com.oliveconnect;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.oliveconnect.service.utilisateurs.CompteService;
import com.oliveconnect.service.utilisateurs.UtilisateurService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

import java.util.Map;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Permanent regression coverage for the Security/JWT layer (step 17) and
 * its follow-up fixes -- converted from scratch verification tests that
 * were run and deleted at the time (see step 17's and the fix round's commit
 * messages), not written from scratch now. Requires a real MongoDB
 * connection (same requirement as OliveConnectApplicationTests); a
 * replica-set-backed one isn't needed here specifically, since nothing
 * exercised by this class is @Transactional.
 */
@SpringBootTest
@AutoConfigureMockMvc
class AuthenticationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private CompteService compteService;
    @Autowired private UtilisateurService utilisateurService;
    @Autowired private ObjectMapper objectMapper;

    @Test
    void loginFailsWithWrongPassword() throws Exception {
        String email = "wrongpass-" + System.nanoTime() + "@example.com";
        compteService.creerChefEquipe("X", "Y", email, "000", "bonmotdepasse", "CHEF-TEST-" + System.nanoTime());

        mockMvc.perform(post("/api/auth/login")
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(Map.of("email", email, "motDePasse", "mauvais"))))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void afterFiveWrongPasswordsTheEmailIsBlockedEvenWithTheRightPassword() throws Exception {
        String email = "brute-force-" + System.nanoTime() + "@example.com";
        compteService.creerChefEquipe("X", "Y", email, "000", "bonmotdepasse", "CHEF-BF-" + System.nanoTime());

        for (int i = 0; i < 5; i++) {
            mockMvc.perform(post("/api/auth/login").contentType("application/json")
                            .content(objectMapper.writeValueAsString(Map.of("email", email, "motDePasse", "mauvais-" + i))))
                    .andExpect(status().isUnauthorized());
        }
        // Blocked now -- the right password doesn't help, and the email's case doesn't get around it.
        mockMvc.perform(post("/api/auth/login").contentType("application/json")
                        .content(objectMapper.writeValueAsString(Map.of("email", email.toUpperCase(), "motDePasse", "bonmotdepasse"))))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists("Retry-After"));
    }

    @Test
    void emailIsCaseInsensitiveForLoginAndUniqueness() throws Exception {
        String email = "Casse-" + System.nanoTime() + "@Example.COM";
        compteService.creerChefEquipe("X", "Y", email, "000", "bonmotdepasse", "CHEF-CASE-" + System.nanoTime());

        // Stored in lowercase, found whatever the case typed at login.
        org.junit.jupiter.api.Assertions.assertTrue(utilisateurService.trouverParEmail(email.toLowerCase()).isPresent());
        mockMvc.perform(post("/api/auth/login").contentType("application/json")
                        .content(objectMapper.writeValueAsString(Map.of("email", "  " + email.toUpperCase() + " ", "motDePasse", "bonmotdepasse"))))
                .andExpect(status().isOk());

        // Same address with a different case is a duplicate.
        org.junit.jupiter.api.Assertions.assertThrows(com.oliveconnect.exception.ConflitMetierException.class,
                () -> compteService.creerChefEquipe("X", "Y", email.toLowerCase(), "000", "autre-mdp-123", "CHEF-CASE2-" + System.nanoTime()));
    }

    @Test
    void loginRejectsBlankCredentialsWithA400() throws Exception {
        mockMvc.perform(post("/api/auth/login")
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(Map.of("email", "", "motDePasse", ""))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.champs.email").exists())
                .andExpect(jsonPath("$.champs.motDePasse").exists());
    }

    @Test
    void loginSucceedsAndTokenUnlocksProtectedEndpoints() throws Exception {
        String email = "login-ok-" + System.nanoTime() + "@example.com";
        compteService.creerChefEquipe("A", "B", email, "111", "motdepasse123", "CHEF-TEST-" + System.nanoTime());

        String token = seConnecterEtRecupererToken(email, "motdepasse123");

        // No token at all -> security blocks before the dispatcher even looks for a matching controller.
        mockMvc.perform(get("/api/does-not-exist")).andExpect(status().isUnauthorized());

        // Garbage token -> same rejection as no token.
        mockMvc.perform(get("/api/does-not-exist").header("Authorization", "Bearer garbage.not.a.jwt"))
                .andExpect(status().isUnauthorized());

        // Valid token -> security lets it through; THEN the dispatcher 404s because no such endpoint exists.
        // Proves authentication and routing are two separate, correctly-cooperating concerns.
        mockMvc.perform(get("/api/does-not-exist").header("Authorization", "Bearer " + token))
                .andExpect(status().isNotFound());
    }

    @Test
    void deactivatingAnAccountRevokesItsExistingTokenImmediately() throws Exception {
        String email = "revocation-" + System.nanoTime() + "@example.com";
        var compte = compteService.creerChefEquipe("Rev", "Oke", email, "222", "motdepasse123", "CHEF-TEST-" + System.nanoTime());

        String token = seConnecterEtRecupererToken(email, "motdepasse123");

        // The token works while the account is active.
        mockMvc.perform(get("/api/does-not-exist").header("Authorization", "Bearer " + token))
                .andExpect(status().isNotFound());

        // Deactivate -- the SAME still-unexpired token must stop authenticating immediately,
        // not stay valid until it naturally expires (the gap TokenRevocationRegistry closes).
        utilisateurService.desactiverCompte(compte.getId());
        mockMvc.perform(get("/api/does-not-exist").header("Authorization", "Bearer " + token))
                .andExpect(status().isUnauthorized());

        // Reactivating restores it.
        utilisateurService.activerCompte(compte.getId());
        mockMvc.perform(get("/api/does-not-exist").header("Authorization", "Bearer " + token))
                .andExpect(status().isNotFound());
    }

    @Test
    void publicEndpointsStayPublic() throws Exception {
        mockMvc.perform(get("/actuator/health")).andExpect(status().isOk());
        mockMvc.perform(get("/v3/api-docs")).andExpect(status().isOk());
    }

    private String seConnecterEtRecupererToken(String email, String motDePasse) throws Exception {
        String reponseJson = mockMvc.perform(post("/api/auth/login")
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(Map.of("email", email, "motDePasse", motDePasse))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isNotEmpty())
                .andReturn().getResponse().getContentAsString();
        @SuppressWarnings("unchecked")
        Map<String, Object> reponse = objectMapper.readValue(reponseJson, Map.class);
        return (String) reponse.get("token");
    }
}
