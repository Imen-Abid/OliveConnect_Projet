package com.oliveconnect.service.utilisateurs;

import com.oliveconnect.entity.enums.StatutDemandeInscription;
import com.oliveconnect.entity.utilisateurs.Agriculteur;
import com.oliveconnect.entity.utilisateurs.DemandeInscription;
import com.oliveconnect.exception.ConflitMetierException;
import com.oliveconnect.exception.RessourceIntrouvableException;
import com.oliveconnect.repository.utilisateurs.DemandeInscriptionRepository;
import com.oliveconnect.repository.utilisateurs.UtilisateurRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

/** Backs the V05/A01 "demander une inscription" use case and its AD-side acceptance/refusal. */
@Slf4j
@Service
public class DemandeInscriptionService {

    private final DemandeInscriptionRepository demandeInscriptionRepository;
    private final UtilisateurRepository utilisateurRepository;
    private final CompteService compteService;
    private final PasswordEncoder passwordEncoder;

    public DemandeInscriptionService(DemandeInscriptionRepository demandeInscriptionRepository,
                                      UtilisateurRepository utilisateurRepository,
                                      CompteService compteService,
                                      PasswordEncoder passwordEncoder) {
        this.demandeInscriptionRepository = demandeInscriptionRepository;
        this.utilisateurRepository = utilisateurRepository;
        this.compteService = compteService;
        this.passwordEncoder = passwordEncoder;
    }

    public DemandeInscription soumettre(String nom, String prenom, String email, String telephone,
                                         String motDePasseClair, String adresse, String commentaire) {
        if (utilisateurRepository.existsByEmail(email)) {
            throw new ConflitMetierException("Un compte existe déjà avec cet email: " + email);
        }
        if (demandeInscriptionRepository.findByEmail(email).isPresent()) {
            throw new ConflitMetierException("Une demande d'inscription est déjà en cours pour cet email: " + email);
        }

        DemandeInscription demande = new DemandeInscription();
        demande.setNom(nom);
        demande.setPrenom(prenom);
        demande.setEmail(email);
        demande.setTelephone(telephone);
        // Hashed immediately, same as every other Utilisateur.motDePasse -- never stored in clear, even while pending.
        demande.setMotDePasse(passwordEncoder.encode(motDePasseClair));
        demande.setAdresse(adresse);
        demande.setCommentaire(commentaire);
        demande.setDateDemande(LocalDateTime.now());
        demande.setStatut(StatutDemandeInscription.EN_ATTENTE);
        return demandeInscriptionRepository.save(demande);
    }

    /** Backs the Administrateur's pending-requests queue. */
    public List<DemandeInscription> listerEnAttente() {
        return demandeInscriptionRepository.findByStatut(StatutDemandeInscription.EN_ATTENTE);
    }

    /**
     * Accepts the request and creates the real Agriculteur account as one
     * MongoDB transaction: marking the demande ACCEPTEE and inserting the new
     * Agriculteur either both happen or neither does. This is exactly the
     * scenario the replica-set switch (infra fix round, a few steps back)
     * exists for -- without MongoConfig's MongoTransactionManager bean and a
     * replica-set-backed Mongo, @Transactional here would either be silently
     * ignored or throw at runtime, not actually protect anything.
     */
    @Transactional
    public Agriculteur accepter(String demandeId, String administrateurId) {
        DemandeInscription demande = trouverOuEchouer(demandeId);
        exigerEnAttente(demande);

        // numeroAdherent is left null on purpose: the diagram/spec never
        // specifies a numbering scheme, and generating one isn't this
        // service's call to make without a real business rule for it.
        Agriculteur agriculteur = compteService.creerAgriculteurAvecMotDePasseHache(
                demande.getNom(), demande.getPrenom(), demande.getEmail(), demande.getTelephone(),
                demande.getMotDePasse(), null, demande.getAdresse());

        demande.setStatut(StatutDemandeInscription.ACCEPTEE);
        demande.setAdministrateurId(administrateurId);
        demandeInscriptionRepository.save(demande);
        log.info("Demande d'inscription {} acceptée par l'administrateur {} -- compte Agriculteur {} créé", demandeId, administrateurId, agriculteur.getId());

        return agriculteur;
    }

    public DemandeInscription refuser(String demandeId, String administrateurId) {
        DemandeInscription demande = trouverOuEchouer(demandeId);
        exigerEnAttente(demande);
        demande.setStatut(StatutDemandeInscription.REFUSEE);
        demande.setAdministrateurId(administrateurId);
        DemandeInscription sauvegardee = demandeInscriptionRepository.save(demande);
        log.info("Demande d'inscription {} refusée par l'administrateur {}", demandeId, administrateurId);
        return sauvegardee;
    }

    private DemandeInscription trouverOuEchouer(String demandeId) {
        return demandeInscriptionRepository.findById(demandeId)
                .orElseThrow(() -> new RessourceIntrouvableException("Demande introuvable: " + demandeId));
    }

    private void exigerEnAttente(DemandeInscription demande) {
        if (demande.getStatut() != StatutDemandeInscription.EN_ATTENTE) {
            throw new ConflitMetierException("Cette demande a déjà été traitée.");
        }
    }
}
