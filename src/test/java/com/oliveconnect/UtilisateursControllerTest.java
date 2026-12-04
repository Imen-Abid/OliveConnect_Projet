package com.oliveconnect;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.oliveconnect.entity.utilisateurs.DemandeInscription;
import com.oliveconnect.repository.utilisateurs.DemandeInscriptionRepository;
import com.oliveconnect.service.email.EmailService;
import com.oliveconnect.service.utilisateurs.CompteService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.Map;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.verify;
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
    @Autowired private DemandeInscriptionRepository demandeInscriptionRepository;

    /** No real SMTP in tests: the mock lets each test read the code/link that would have been emailed. */
    @MockBean private EmailService emailService;

    @Test
    void soumettreInscriptionIsPublicStartsUnverifiedAndRejectsADuplicateOnceVerified() throws Exception {
        String email = "inscription-http-" + System.nanoTime() + "@example.com";
        Map<String, String> requete = Map.of(
                "nom", "Ben Salah", "prenom", "Mohamed", "email", email, "telephone", "20111222",
                "motDePasse", "motdepasse123", "adresse", "Sfax", "commentaire", "Nouveau membre");

        // No Authorization header at all -- must still succeed, this is the one public write endpoint besides login.
        mockMvc.perform(post("/api/inscriptions").contentType("application/json")
                        .content(objectMapper.writeValueAsString(requete)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.email").value(email))
                .andExpect(jsonPath("$.statut").value("EMAIL_NON_VERIFIE"))
                .andExpect(jsonPath("$.motDePasse").doesNotExist())
                .andExpect(jsonPath("$.codeVerificationHash").doesNotExist());

        // Still unverified: submitting again simply replaces it (so nobody can block an email by registering it first).
        mockMvc.perform(post("/api/inscriptions").contentType("application/json")
                        .content(objectMapper.writeValueAsString(requete)))
                .andExpect(status().isCreated());

        verifierEmailAvecLeCodeRecu(email);

        // Verified and waiting for the admin: a duplicate is now a conflict.
        mockMvc.perform(post("/api/inscriptions").contentType("application/json")
                        .content(objectMapper.writeValueAsString(requete)))
                .andExpect(status().isConflict());
    }

    @Test
    void unverifiedInscriptionIsHiddenFromTheAdminAndCannotBeAccepted() throws Exception {
        String adminToken = creerCompteEtSeConnecter("ADMINISTRATEUR", "Admin", "NonVerifie");
        String email = "inscription-nonverifiee-" + System.nanoTime() + "@example.com";
        String demandeId = soumettre(email, "motdepasse123");

        mockMvc.perform(get("/api/inscriptions/en-attente").header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id == '" + demandeId + "')]").doesNotExist());

        mockMvc.perform(post("/api/inscriptions/" + demandeId + "/accepter").header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isConflict());

        // The unverified request is in MongoDB's TTL index: it will be deleted automatically if never verified.
        DemandeInscription demande = demandeInscriptionRepository.findById(demandeId).orElseThrow();
        org.junit.jupiter.api.Assertions.assertNotNull(demande.getExpireAt());
    }

    @Test
    void wrongCodesAreCountedThenTheCodeIsBurntAndANewOneWorks() throws Exception {
        String email = "inscription-mauvais-code-" + System.nanoTime() + "@example.com";
        soumettre(email, "motdepasse123");
        String bonCode = dernierCodeEnvoye(email);
        String mauvaisCode = bonCode.equals("000000") ? "111111" : "000000";

        for (int i = 0; i < 5; i++) {
            mockMvc.perform(post("/api/inscriptions/verifier-email").contentType("application/json")
                            .content(objectMapper.writeValueAsString(Map.of("email", email, "code", mauvaisCode))))
                    .andExpect(status().isBadRequest());
        }
        // 5 wrong codes: even the right code is now refused.
        mockMvc.perform(post("/api/inscriptions/verifier-email").contentType("application/json")
                        .content(objectMapper.writeValueAsString(Map.of("email", email, "code", bonCode))))
                .andExpect(status().isBadRequest());

        // Resend is rate-limited (a code was just sent)...
        mockMvc.perform(post("/api/inscriptions/renvoyer-code").contentType("application/json")
                        .content(objectMapper.writeValueAsString(Map.of("email", email))))
                .andExpect(status().isConflict());

        // ...so pretend the last send was 2 minutes ago, then a new code can be requested and works.
        DemandeInscription demande = demandeInscriptionRepository.findByEmail(email).orElseThrow();
        demande.setDernierEnvoiCode(Instant.now().minusSeconds(120));
        demandeInscriptionRepository.save(demande);

        mockMvc.perform(post("/api/inscriptions/renvoyer-code").contentType("application/json")
                        .content(objectMapper.writeValueAsString(Map.of("email", email))))
                .andExpect(status().isOk());
        verifierEmailAvecLeCodeRecu(email);
    }

    @Test
    void anExpiredCodeIsRefused() throws Exception {
        String email = "inscription-expire-" + System.nanoTime() + "@example.com";
        soumettre(email, "motdepasse123");
        String code = dernierCodeEnvoye(email);

        DemandeInscription demande = demandeInscriptionRepository.findByEmail(email).orElseThrow();
        demande.setCodeExpiration(Instant.now().minusSeconds(1));
        demandeInscriptionRepository.save(demande);

        mockMvc.perform(post("/api/inscriptions/verifier-email").contentType("application/json")
                        .content(objectMapper.writeValueAsString(Map.of("email", email, "code", code))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("expiré")));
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
        String demandeId = soumettre(email, "motdepasse456");
        verifierEmailAvecLeCodeRecu(email);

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
        String demandeId = soumettre(email, "motdepasse789");
        verifierEmailAvecLeCodeRecu(email);

        mockMvc.perform(post("/api/inscriptions/" + demandeId + "/refuser").header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.statut").value("REFUSEE"));

        // A refused applicant must not be able to log in -- no account was ever created.
        mockMvc.perform(post("/api/auth/login").contentType("application/json")
                        .content(objectMapper.writeValueAsString(Map.of("email", email, "motDePasse", "motdepasse789"))))
                .andExpect(status().isUnauthorized());

        // A refused applicant may apply again later (their old REFUSEE request doesn't block the email forever).
        soumettre(email, "motdepasse789");
    }

    @Test
    void compteControllerIsAdminOnlyAndNeverLeaksThePasswordHash() throws Exception {
        String chefToken = creerCompteEtSeConnecter("CHEF_EQUIPE", "NotAnAdmin", "User");
        Map<String, String> requeteChefEquipe = Map.of(
                "nom", "Mansour", "prenom", "Ali", "email", "chef-forbidden-" + System.nanoTime() + "@example.com",
                "telephone", "20777888", "matricule", "CHEF-" + System.nanoTime());
        mockMvc.perform(post("/api/comptes/chefs-equipe").header("Authorization", "Bearer " + chefToken)
                        .contentType("application/json").content(objectMapper.writeValueAsString(requeteChefEquipe)))
                .andExpect(status().isForbidden());

        String adminToken = creerCompteEtSeConnecter("ADMINISTRATEUR", "Admin", "Provisioning");
        Map<String, String> requeteResponsable = Map.of(
                "nom", "Haddad", "prenom", "Nadia", "email", "resp-pressoir-" + System.nanoTime() + "@example.com",
                "telephone", "20999000");
        mockMvc.perform(post("/api/comptes/responsables-pressoir").header("Authorization", "Bearer " + adminToken)
                        .contentType("application/json").content(objectMapper.writeValueAsString(requeteResponsable)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.role").value("RESPONSABLE_PRESSOIR"))
                .andExpect(jsonPath("$.motDePasse").doesNotExist())
                .andExpect(jsonPath("$.invitationTokenHash").doesNotExist());
    }

    @Test
    void anInvitedAccountIsInactiveUntilItsOwnerChoosesAPasswordThroughTheLink() throws Exception {
        String adminToken = creerCompteEtSeConnecter("ADMINISTRATEUR", "Admin", "Invitation");
        String email = "invite-" + System.nanoTime() + "@example.com";
        String corpsJson = mockMvc.perform(post("/api/comptes/responsables-collecte").header("Authorization", "Bearer " + adminToken)
                        .contentType("application/json").content(objectMapper.writeValueAsString(Map.of(
                                "nom", "Invite", "prenom", "Salma", "email", email, "telephone", "20121212"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.actif").value(false))
                .andExpect(jsonPath("$.invitationEnAttente").value(true))
                .andReturn().getResponse().getContentAsString();
        String compteId = (String) objectMapper.readValue(corpsJson, Map.class).get("id");
        String premierJeton = dernierJetonInvitation(email);

        // The admin can't just flip it to "actif": nobody would have a password for it.
        mockMvc.perform(put("/api/utilisateurs/" + compteId + "/activer").header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isConflict());

        // The admin resends the invitation: the first link stops working.
        mockMvc.perform(post("/api/comptes/" + compteId + "/renvoyer-invitation").header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("RESPONSABLE_COLLECTE"));
        String nouveauJeton = dernierJetonInvitation(email);
        mockMvc.perform(post("/api/auth/activer-compte").contentType("application/json")
                        .content(objectMapper.writeValueAsString(Map.of("token", premierJeton, "motDePasse", "monmotdepasse1"))))
                .andExpect(status().isBadRequest());

        // The owner opens the new link and chooses a password: activated and logged in at once.
        mockMvc.perform(post("/api/auth/activer-compte").contentType("application/json")
                        .content(objectMapper.writeValueAsString(Map.of("token", nouveauJeton, "motDePasse", "monmotdepasse1"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isNotEmpty())
                .andExpect(jsonPath("$.role").value("RESPONSABLE_COLLECTE"));

        mockMvc.perform(post("/api/auth/login").contentType("application/json")
                        .content(objectMapper.writeValueAsString(Map.of("email", email, "motDePasse", "monmotdepasse1"))))
                .andExpect(status().isOk());

        // The link works only once, and there's nothing left to resend.
        mockMvc.perform(post("/api/auth/activer-compte").contentType("application/json")
                        .content(objectMapper.writeValueAsString(Map.of("token", nouveauJeton, "motDePasse", "autre-mdp-123"))))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post("/api/comptes/" + compteId + "/renvoyer-invitation").header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isConflict());
    }

    @Test
    void administrateurCanListAndSearchAccountsButAChefEquipeCannot() throws Exception {
        String adminToken = creerCompteEtSeConnecter("ADMINISTRATEUR", "Admin", "Liste");
        String chefToken = creerCompteEtSeConnecter("CHEF_EQUIPE", "Chef", "Liste");
        String marque = "liste" + System.nanoTime();
        compteService.creerResponsableCollecte("Recherche", "Test", marque + "@example.com", "20000000", "motdepasse123");

        mockMvc.perform(get("/api/utilisateurs").header("Authorization", "Bearer " + chefToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/utilisateurs").param("taille", "5").header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.contenu.length()").value(5))
                .andExpect(jsonPath("$.taille").value(5))
                .andExpect(jsonPath("$.contenu[0].motDePasse").doesNotExist());

        mockMvc.perform(get("/api/utilisateurs").param("recherche", marque.toUpperCase()).header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.contenu[0].email").value(marque + "@example.com"))
                .andExpect(jsonPath("$.contenu[0].role").value("RESPONSABLE_COLLECTE"));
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

    /** Public registration request; returns its id. Starts EMAIL_NON_VERIFIE. */
    private String soumettre(String email, String motDePasse) throws Exception {
        Map<String, String> requete = Map.of(
                "nom", "Testeur", "prenom", "Inscription", "email", email, "telephone", "20333444",
                "motDePasse", motDePasse, "adresse", "Sfax", "commentaire", "");
        String corpsJson = mockMvc.perform(post("/api/inscriptions").contentType("application/json")
                        .content(objectMapper.writeValueAsString(requete)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.statut").value("EMAIL_NON_VERIFIE"))
                .andReturn().getResponse().getContentAsString();
        return (String) objectMapper.readValue(corpsJson, Map.class).get("id");
    }

    /** The 6-digit code most recently "emailed" to this address (captured from the mocked EmailService). */
    private String dernierCodeEnvoye(String email) {
        ArgumentCaptor<String> code = ArgumentCaptor.forClass(String.class);
        verify(emailService, atLeastOnce()).envoyerCodeVerification(eq(email), any(), code.capture(), anyLong());
        return code.getValue();
    }

    /** The invitation token most recently "emailed" to this address. */
    private String dernierJetonInvitation(String email) {
        ArgumentCaptor<String> jeton = ArgumentCaptor.forClass(String.class);
        verify(emailService, atLeastOnce()).envoyerInvitation(eq(email), any(), any(), jeton.capture(), anyLong());
        return jeton.getValue();
    }

    private void verifierEmailAvecLeCodeRecu(String email) throws Exception {
        mockMvc.perform(post("/api/inscriptions/verifier-email").contentType("application/json")
                        .content(objectMapper.writeValueAsString(Map.of("email", email, "code", dernierCodeEnvoye(email)))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.statut").value("EN_ATTENTE"));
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
