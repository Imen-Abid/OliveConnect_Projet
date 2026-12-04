package com.oliveconnect.service.utilisateurs;

import com.oliveconnect.entity.enums.StatutDemandeInscription;
import com.oliveconnect.entity.utilisateurs.Agriculteur;
import com.oliveconnect.entity.utilisateurs.DemandeInscription;
import com.oliveconnect.exception.ConflitMetierException;
import com.oliveconnect.exception.RequeteInvalideException;
import com.oliveconnect.exception.RessourceIntrouvableException;
import com.oliveconnect.repository.utilisateurs.DemandeInscriptionRepository;
import com.oliveconnect.repository.utilisateurs.UtilisateurRepository;
import com.oliveconnect.security.JetonsSecurite;
import com.oliveconnect.service.email.EmailService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

/**
 * Backs the V05/A01 "demander une inscription" use case and its AD-side acceptance/refusal.
 *
 * Email verification: a new request starts as EMAIL_NON_VERIFIE and a 6-digit
 * code is emailed to the applicant. Only once they type it back
 * (verifierEmail) does the request become EN_ATTENTE and reach the
 * Administrateur's queue -- so an account can never be created for an email
 * address nobody proved they own. Unverified requests are deleted by MongoDB
 * itself after DUREE_VIE_NON_VERIFIEE (TTL index on DemandeInscription.expireAt).
 */
@Slf4j
@Service
public class DemandeInscriptionService {

    private final DemandeInscriptionRepository demandeInscriptionRepository;
    private final UtilisateurRepository utilisateurRepository;
    private final CompteService compteService;
    private final PasswordEncoder passwordEncoder;
    private final JetonsSecurite jetonsSecurite;
    private final EmailService emailService;

    static final Duration VALIDITE_CODE = Duration.ofMinutes(15);
    static final int TENTATIVES_MAX = 5;
    static final Duration DELAI_ENTRE_DEUX_ENVOIS = Duration.ofSeconds(60);
    static final Duration DUREE_VIE_NON_VERIFIEE = Duration.ofHours(24);

    public DemandeInscriptionService(DemandeInscriptionRepository demandeInscriptionRepository,
                                      UtilisateurRepository utilisateurRepository,
                                      CompteService compteService,
                                      PasswordEncoder passwordEncoder,
                                      JetonsSecurite jetonsSecurite,
                                      EmailService emailService) {
        this.demandeInscriptionRepository = demandeInscriptionRepository;
        this.utilisateurRepository = utilisateurRepository;
        this.compteService = compteService;
        this.passwordEncoder = passwordEncoder;
        this.jetonsSecurite = jetonsSecurite;
        this.emailService = emailService;
    }

    public DemandeInscription soumettre(String nom, String prenom, String email, String telephone,
                                         String motDePasseClair, String adresse, String commentaire) {
        email = Emails.normaliser(email);
        if (utilisateurRepository.existsByEmail(email)) {
            throw new ConflitMetierException("Un compte existe déjà avec cet email: " + email);
        }
        Optional<DemandeInscription> existante = demandeInscriptionRepository.findByEmail(email);
        if (existante.isPresent()) {
            if (existante.get().getStatut() == StatutDemandeInscription.EN_ATTENTE) {
                throw new ConflitMetierException("Une demande d'inscription est déjà en cours pour cet email: " + email);
            }
            // EMAIL_NON_VERIFIE (never confirmed -- possibly typed by someone else),
            // REFUSEE (the applicant may apply again) or an old ACCEPTEE whose account
            // no longer exists: replaced by this new request. Only proving ownership
            // of the mailbox (the code) moves a request forward, so replacing an
            // unverified one costs its real owner nothing.
            demandeInscriptionRepository.delete(existante.get());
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
        demande.setStatut(StatutDemandeInscription.EMAIL_NON_VERIFIE);
        String code = preparerNouveauCode(demande);
        DemandeInscription sauvegardee = demandeInscriptionRepository.save(demande);
        emailService.envoyerCodeVerification(email, prenom, code, VALIDITE_CODE.toMinutes());
        return sauvegardee;
    }

    /**
     * The applicant types the 6-digit code they received. Correct -> the request
     * becomes EN_ATTENTE (visible to the Administrateur) and leaves the TTL index.
     * Wrong -> counted; after TENTATIVES_MAX wrong codes the code is burnt, so
     * guessing 1 of 1,000,000 values is not a realistic attack.
     */
    public DemandeInscription verifierEmail(String email, String code) {
        DemandeInscription demande = trouverNonVerifieeOuEchouer(email);
        Instant maintenant = Instant.now();

        int tentatives = demande.getTentativesCode() == null ? 0 : demande.getTentativesCode();
        if (demande.getCodeVerificationHash() == null || tentatives >= TENTATIVES_MAX) {
            throw new RequeteInvalideException("Trop de codes incorrects. Demandez un nouveau code.");
        }
        if (demande.getCodeExpiration() == null || maintenant.isAfter(demande.getCodeExpiration())) {
            throw new RequeteInvalideException("Ce code a expiré. Demandez un nouveau code.");
        }
        if (!passwordEncoder.matches(code, demande.getCodeVerificationHash())) {
            tentatives++;
            demande.setTentativesCode(tentatives);
            int restantes = TENTATIVES_MAX - tentatives;
            if (restantes <= 0) {
                demande.setCodeVerificationHash(null);
            }
            demandeInscriptionRepository.save(demande);
            throw new RequeteInvalideException(restantes > 0
                    ? "Code incorrect. Il vous reste " + restantes + " essai(s)."
                    : "Code incorrect. Trop d'essais : demandez un nouveau code.");
        }

        demande.setStatut(StatutDemandeInscription.EN_ATTENTE);
        demande.setCodeVerificationHash(null);
        demande.setCodeExpiration(null);
        demande.setTentativesCode(null);
        demande.setDernierEnvoiCode(null);
        demande.setExpireAt(null);
        log.info("Email vérifié pour la demande d'inscription {}", demande.getId());
        return demandeInscriptionRepository.save(demande);
    }

    /** Sends a fresh code (the previous one stops working), at most once per DELAI_ENTRE_DEUX_ENVOIS. */
    public DemandeInscription renvoyerCode(String email) {
        DemandeInscription demande = trouverNonVerifieeOuEchouer(email);
        if (demande.getDernierEnvoiCode() != null
                && Instant.now().isBefore(demande.getDernierEnvoiCode().plus(DELAI_ENTRE_DEUX_ENVOIS))) {
            throw new ConflitMetierException("Un code vient d'être envoyé. Patientez une minute avant d'en demander un autre.");
        }
        String code = preparerNouveauCode(demande);
        DemandeInscription sauvegardee = demandeInscriptionRepository.save(demande);
        emailService.envoyerCodeVerification(demande.getEmail(), demande.getPrenom(), code, VALIDITE_CODE.toMinutes());
        return sauvegardee;
    }

    /** Generates a code, stores only its hash, resets the attempt counter and pushes the TTL deadline back. Returns the clear code to email. */
    private String preparerNouveauCode(DemandeInscription demande) {
        String code = jetonsSecurite.genererCodeASixChiffres();
        Instant maintenant = Instant.now();
        demande.setCodeVerificationHash(passwordEncoder.encode(code));
        demande.setCodeExpiration(maintenant.plus(VALIDITE_CODE));
        demande.setTentativesCode(0);
        demande.setDernierEnvoiCode(maintenant);
        demande.setExpireAt(maintenant.plus(DUREE_VIE_NON_VERIFIEE));
        return code;
    }

    private DemandeInscription trouverNonVerifieeOuEchouer(String email) {
        DemandeInscription demande = demandeInscriptionRepository.findByEmail(Emails.normaliser(email))
                .orElseThrow(() -> new RessourceIntrouvableException(
                        "Aucune demande d'inscription en attente de vérification pour cet email. Elle a peut-être expiré : recommencez l'inscription."));
        if (demande.getStatut() != StatutDemandeInscription.EMAIL_NON_VERIFIE) {
            throw new ConflitMetierException("L'email de cette demande est déjà vérifié.");
        }
        return demande;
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
        if (demande.getStatut() == StatutDemandeInscription.EMAIL_NON_VERIFIE) {
            throw new ConflitMetierException("Le demandeur n'a pas encore confirmé son adresse email.");
        }
        if (demande.getStatut() != StatutDemandeInscription.EN_ATTENTE) {
            throw new ConflitMetierException("Cette demande a déjà été traitée.");
        }
    }
}
