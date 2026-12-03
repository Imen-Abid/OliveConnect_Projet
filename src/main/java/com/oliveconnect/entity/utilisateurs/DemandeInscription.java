package com.oliveconnect.entity.utilisateurs;

import com.oliveconnect.entity.enums.StatutDemandeInscription;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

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
}
