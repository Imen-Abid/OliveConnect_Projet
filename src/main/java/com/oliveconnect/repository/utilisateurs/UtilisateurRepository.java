package com.oliveconnect.repository.utilisateurs;

import com.oliveconnect.entity.utilisateurs.Utilisateur;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.Optional;

/**
 * Base repository over the abstract Utilisateur type, used for the one thing
 * that's genuinely cross-role: login. "email" is unique across all six
 * profiles in the single "utilisateurs" collection, so authentication has to
 * query the base type — Spring Data reads the hidden _class field and hands
 * back the correct concrete subtype (Agriculteur, ChefEquipe, ...) without
 * any casting on our part.
 */
public interface UtilisateurRepository extends MongoRepository<Utilisateur, String> {

    Optional<Utilisateur> findByEmail(String email);

    boolean existsByEmail(String email);

    /** Invitation link -> the pending account it belongs to (see Utilisateur.invitationTokenHash). */
    Optional<Utilisateur> findByInvitationTokenHash(String invitationTokenHash);

    /** Admin account list search (text is matched literally -- Spring Data escapes regex characters). */
    Page<Utilisateur> findByEmailContainingIgnoreCaseOrNomContainingIgnoreCaseOrPrenomContainingIgnoreCase(
            String email, String nom, String prenom, Pageable pageable);
}
