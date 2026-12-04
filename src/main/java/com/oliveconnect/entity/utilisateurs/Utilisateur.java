package com.oliveconnect.entity.utilisateurs;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;
import java.time.LocalDateTime;

/**
 * Base type for every account in the system. All six profiles are persisted
 * in the same "utilisateurs" collection; Spring Data tells them apart using
 * the hidden "_class" field it writes automatically for polymorphic types.
 */
@Document(collection = "utilisateurs")
@Getter
@Setter
@NoArgsConstructor
public abstract class Utilisateur {

    @Id
    private String id;

    private String nom;

    private String prenom;

    @Indexed(unique = true)
    private String email;

    private String telephone;

    private String motDePasse;

    private Boolean actif;

    private LocalDateTime dateCreation;

    /** Manual reference to Role#id (no @DBRef — see step explanation). */
    @Indexed
    private String roleId;

    /**
     * Account created by an Administrateur and not activated yet: SHA-256 hash
     * of the token in the invitation link emailed to the person (the token
     * itself is never stored). The person opens the link, chooses their own
     * password, and both fields are cleared. Null for every other account.
     * Sparse: only the few pending invitations are in the index.
     */
    @Indexed(unique = true, sparse = true)
    private String invitationTokenHash;

    private Instant invitationExpiration;
}
