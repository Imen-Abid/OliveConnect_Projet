package com.oliveconnect;

import com.oliveconnect.entity.enums.StatutDemandeInscription;
import com.oliveconnect.entity.utilisateurs.Agriculteur;
import com.oliveconnect.entity.utilisateurs.DemandeInscription;
import com.oliveconnect.entity.utilisateurs.Utilisateur;
import com.oliveconnect.exception.RessourceIntrouvableException;
import com.oliveconnect.repository.utilisateurs.DemandeInscriptionRepository;
import com.oliveconnect.repository.utilisateurs.UtilisateurRepository;
import com.oliveconnect.service.email.EmailService;
import com.oliveconnect.service.utilisateurs.DemandeInscriptionService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;

/**
 * Permanent regression coverage for the first @Transactional code in the
 * project (step 12) -- converted from a scratch test run (and deleted) at
 * the time. Needs a real replica-set-backed MongoDB (see
 * docker-compose.yml / the devcontainer); @Transactional throws at runtime
 * against a plain standalone instance.
 */
@SpringBootTest
class DemandeInscriptionAcceptanceTest {

    @Autowired private DemandeInscriptionService demandeInscriptionService;
    @Autowired private DemandeInscriptionRepository demandeInscriptionRepository;
    @Autowired private UtilisateurRepository utilisateurRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @MockBean private EmailService emailService;

    @Test
    void soumettreThenAccepterCreatesAgriculteurAtomicallyWithoutDoubleHashing() {
        String email = "inscription-" + System.nanoTime() + "@example.com";
        String motDePasseClair = "mot-de-passe-clair-123";

        DemandeInscription demande = demandeInscriptionService.soumettre(
                "Ben Ali", "Ahmed", email, "22111222", motDePasseClair, "Sfax", "Test");
        assertEquals(StatutDemandeInscription.EMAIL_NON_VERIFIE, demande.getStatut());
        assertNotEquals(motDePasseClair, demande.getMotDePasse(), "password must be hashed, never stored in clear");

        ArgumentCaptor<String> code = ArgumentCaptor.forClass(String.class);
        verify(emailService).envoyerCodeVerification(eq(email), any(), code.capture(), anyLong());
        assertNotEquals(code.getValue(), demande.getCodeVerificationHash(), "the code must be hashed, never stored in clear");
        demande = demandeInscriptionService.verifierEmail(email, code.getValue());
        assertEquals(StatutDemandeInscription.EN_ATTENTE, demande.getStatut());
        assertNull(demande.getExpireAt(), "a verified request must leave the TTL index");

        Agriculteur agriculteur = demandeInscriptionService.accepter(demande.getId(), "admin-test-id");

        assertEquals(email, agriculteur.getEmail());
        assertTrue(passwordEncoder.matches(motDePasseClair, agriculteur.getMotDePasse()),
                "the created account must authenticate with the ORIGINAL clear password (no double-hashing)");

        Optional<Utilisateur> reloaded = utilisateurRepository.findByEmail(email);
        assertTrue(reloaded.isPresent());
        assertInstanceOf(Agriculteur.class, reloaded.get(), "must come back as the correct concrete subtype via _class");

        DemandeInscription reloadedDemande = demandeInscriptionRepository.findById(demande.getId()).orElseThrow();
        assertEquals(StatutDemandeInscription.ACCEPTEE, reloadedDemande.getStatut());
        assertEquals("admin-test-id", reloadedDemande.getAdministrateurId());
    }

    @Test
    void refuserFailsWithRessourceIntrouvableExceptionForAnUnknownDemande() {
        assertThrows(RessourceIntrouvableException.class,
                () -> demandeInscriptionService.refuser("does-not-exist", "admin-test-id"));
    }
}
