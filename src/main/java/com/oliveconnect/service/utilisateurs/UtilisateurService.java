package com.oliveconnect.service.utilisateurs;

import com.oliveconnect.entity.utilisateurs.Utilisateur;
import com.oliveconnect.exception.RessourceIntrouvableException;
import com.oliveconnect.repository.utilisateurs.UtilisateurRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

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

    public UtilisateurService(UtilisateurRepository utilisateurRepository, PasswordEncoder passwordEncoder) {
        this.utilisateurRepository = utilisateurRepository;
        this.passwordEncoder = passwordEncoder;
    }

    public Optional<Utilisateur> trouverParEmail(String email) {
        return utilisateurRepository.findByEmail(email);
    }

    /**
     * Checks a login attempt: the account must exist, be active, and the
     * supplied password must match the stored hash. Returns the matching
     * account (correctly typed via _class, e.g. a real ChefEquipe) if all
     * three hold, empty otherwise. Issues no token -- that's the future
     * Security/JWT step's job; this is the piece it will call into.
     */
    public Optional<Utilisateur> verifierIdentifiants(String email, String motDePasseClair) {
        return utilisateurRepository.findByEmail(email)
                .filter(u -> Boolean.TRUE.equals(u.getActif()))
                .filter(u -> passwordEncoder.matches(motDePasseClair, u.getMotDePasse()));
    }

    public Utilisateur activerCompte(String id) {
        Utilisateur utilisateur = trouverOuEchouer(id);
        utilisateur.setActif(true);
        return utilisateurRepository.save(utilisateur);
    }

    public Utilisateur desactiverCompte(String id) {
        Utilisateur utilisateur = trouverOuEchouer(id);
        utilisateur.setActif(false);
        return utilisateurRepository.save(utilisateur);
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
