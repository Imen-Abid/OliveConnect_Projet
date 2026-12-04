package com.oliveconnect.entity.utilisateurs;

import com.oliveconnect.entity.enums.StatutDemandeInscription;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;
import java.time.LocalDateTime;

/**
 * Not in the original class diagram. StatutDemandeInscription was declared in
 * the Enumerations namespace but never attached to a class, and the spec's
 * V05/A01 "demander une inscription" use case had nowhere to live -- this
 * entity closes that gap.
 *
 * No Utilisateur/Agriculteur account exists yet when this is created: there's
 * nothing to reference. Accepting the request (statut -> ACCEPTEE) is a
 * Service-layer operation that creates the real Agriculteur document
 * separately, using the data captured here.
 */
@Document(collection = "demandes_inscription")
@Getter
@Setter
@NoArgsConstructor
public class DemandeInscription {

    @Id
    private String id;

    private String nom;

    private String prenom;

    /** Unique so the same person can't queue up several pending requests. */
    @Indexed(unique = true)
    private String email;

    private String telephone;

    private String motDePasse;

    private String adresse;

    private LocalDateTime dateDemande;

    private StatutDemandeInscription statut;

    private String commentaire;

    /** Set once an Administrateur decides on it; null while EN_ATTENTE. */
    private String administrateurId;

    // ---- Email verification (statut EMAIL_NON_VERIFIE only; all cleared once verified) ----

    /** BCrypt hash of the 6-digit code emailed to the applicant -- the code itself is never stored. */
    private String codeVerificationHash;

    /** The code stops working after this instant (a few minutes after it was sent). */
    private Instant codeExpiration;

    /** Wrong codes typed for the current code; at the limit the code is burnt and a new one must be requested. */
    private Integer tentativesCode;

    /** When the last code was sent -- enforces a short wait between two "renvoyer le code". */
    private Instant dernierEnvoiCode;

    /**
     * TTL index: MongoDB deletes the document by itself once this instant has
     * passed. Set only while the email is unverified, so an abandoned request
     * (or one made with someone else's email) disappears and frees the email
     * address again. Removed (null) as soon as the email is verified, which
     * takes the document out of the TTL index's reach.
     */
    @Indexed(expireAfter = "0s")
    private Instant expireAt;
}
