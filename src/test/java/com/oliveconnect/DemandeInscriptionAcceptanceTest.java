package com.oliveconnect;

import com.oliveconnect.entity.enums.StatutDemandeInscription;
import com.oliveconnect.entity.utilisateurs.Agriculteur;
import com.oliveconnect.entity.utilisateurs.DemandeInscription;
import com.oliveconnect.entity.utilisateurs.Utilisateur;
import com.oliveconnect.exception.RessourceIntrouvableException;
import com.oliveconnect.repository.utilisateurs.DemandeInscriptionRepository;
import com.oliveconnect.repository.utilisateurs.UtilisateurRepository;
import com.oliveconnect.service.utilisateurs.DemandeInscriptionService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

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

    @Test
    void soumettreThenAccepterCreatesAgriculteurAtomicallyWithoutDoubleHashing() {
        String email = "inscription-" + System.nanoTime() + "@example.com";
        String motDePasseClair = "mot-de-passe-clair-123";

        DemandeInscription demande = demandeInscriptionService.soumettre(
                "Ben Ali", "Ahmed", email, "22111222", motDePasseClair, "Sfax", "Test");
        assertEquals(StatutDemandeInscription.EN_ATTENTE, demande.getStatut());
        assertNotEquals(motDePasseClair, demande.getMotDePasse(), "password must be hashed, never stored in clear");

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
