package com.oliveconnect.service.utilisateurs;

import com.oliveconnect.entity.utilisateurs.Utilisateur;
import com.oliveconnect.exception.ConflitMetierException;
import com.oliveconnect.exception.RessourceIntrouvableException;
import com.oliveconnect.repository.utilisateurs.UtilisateurRepository;
import com.oliveconnect.security.TokenRevocationRegistry;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

import java.util.Optional;

/**
 * Operates on the abstract Utilisateur type for the things that are
 * genuinely cross-role: login and account status. Same reasoning as
 * UtilisateurRepository in step 7 -- email is unique across all six
 * profiles, and "is this account active" doesn't depend on which one it is.
 */
@Service
public class UtilisateurService {

    private final UtilisateurRepository utilisateurRepository;
    private final PasswordEncoder passwordEncoder;
    private final TokenRevocationRegistry tokenRevocationRegistry;

    public UtilisateurService(UtilisateurRepository utilisateurRepository, PasswordEncoder passwordEncoder,
                               TokenRevocationRegistry tokenRevocationRegistry) {
        this.utilisateurRepository = utilisateurRepository;
        this.passwordEncoder = passwordEncoder;
        this.tokenRevocationRegistry = tokenRevocationRegistry;
    }

    public Optional<Utilisateur> trouverParEmail(String email) {
        return utilisateurRepository.findByEmail(Emails.normaliser(email));
    }

    /** Backs the future Controller's "/moi" self-profile endpoint, resolved from the JWT's own userId claim. */
    public Utilisateur trouverParId(String id) {
        return trouverOuEchouer(id);
    }

    /**
     * Checks a login attempt: the account must exist, be active, and the
     * supplied password must match the stored hash. Returns the matching
     * account (correctly typed via _class, e.g. a real ChefEquipe) if all
     * three hold, empty otherwise. Issues no token -- that's the future
     * Security/JWT step's job; this is the piece it will call into.
     */
    public Optional<Utilisateur> verifierIdentifiants(String email, String motDePasseClair) {
        return utilisateurRepository.findByEmail(Emails.normaliser(email))
                .filter(u -> Boolean.TRUE.equals(u.getActif()))
                .filter(u -> passwordEncoder.matches(motDePasseClair, u.getMotDePasse()));
    }

    static final int TAILLE_PAGE_MAX = 100;

    /** Admin account list, newest first, optionally filtered on email/nom/prénom. */
    public Page<Utilisateur> lister(int page, int taille, String recherche) {
        Pageable pageable = PageRequest.of(Math.max(page, 0), Math.min(Math.max(taille, 1), TAILLE_PAGE_MAX),
                Sort.by(Sort.Direction.DESC, "dateCreation"));
        if (recherche == null || recherche.isBlank()) {
            return utilisateurRepository.findAll(pageable);
        }
        String texte = recherche.trim();
        return utilisateurRepository.findByEmailContainingIgnoreCaseOrNomContainingIgnoreCaseOrPrenomContainingIgnoreCase(
                texte, texte, texte, pageable);
    }

    public Utilisateur activerCompte(String id) {
        Utilisateur utilisateur = trouverOuEchouer(id);
        if (utilisateur.getMotDePasse() == null) {
            // An invited account is activated by its owner choosing a password
            // (invitation link), not by an Administrateur: activating it here
            // would give an "active" account nobody can log in to.
            throw new ConflitMetierException(
                    "Ce compte attend que son titulaire choisisse son mot de passe via le lien d'invitation. Renvoyez l'invitation si besoin.");
        }
        utilisateur.setActif(true);
        Utilisateur sauvegarde = utilisateurRepository.save(utilisateur);
        tokenRevocationRegistry.reactiver(id);
        return sauvegarde;
    }

    /**
     * Added after a review: without TokenRevocationRegistry, a deactivated
     * account's EXISTING token kept authenticating successfully until it
     * naturally expired (up to 8h) -- deactivating an account is meant to
     * take effect now, not in a few hours.
     */
    public Utilisateur desactiverCompte(String id) {
        Utilisateur utilisateur = trouverOuEchouer(id);
        utilisateur.setActif(false);
        Utilisateur sauvegarde = utilisateurRepository.save(utilisateur);
        tokenRevocationRegistry.revoquer(id);
        return sauvegarde;
    }

    /** AD02 "modifier...des comptes" for the fields common to every profile. Password changes are a separate, not-yet-built flow. */
    public Utilisateur modifierInformationsPersonnelles(String id, String nom, String prenom, String telephone) {
        Utilisateur utilisateur = trouverOuEchouer(id);
        utilisateur.setNom(nom);
        utilisateur.setPrenom(prenom);
        utilisateur.setTelephone(telephone);
        return utilisateurRepository.save(utilisateur);
    }

    private Utilisateur trouverOuEchouer(String id) {
        return utilisateurRepository.findById(id)
                .orElseThrow(() -> new RessourceIntrouvableException("Utilisateur introuvable: " + id));
    }
}
