package com.oliveconnect.entity.enums;

public enum StatutDemandeInscription {
    /** Submitted, but the applicant hasn't yet typed the 6-digit code sent to their email. Not shown to the Administrateur. */
    EMAIL_NON_VERIFIE,
    /** Email confirmed: waiting for an Administrateur's decision. */
    EN_ATTENTE,
    ACCEPTEE,
    REFUSEE
}
