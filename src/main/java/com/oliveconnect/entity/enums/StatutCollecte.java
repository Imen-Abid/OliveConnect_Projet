package com.oliveconnect.entity.enums;

/**
 * Where the chef d'équipe is on one verger of a tournée (CE06/CE08).
 * NON_REALISEE: not collected; its demande goes back to "à planifier".
 */
public enum StatutCollecte {
    A_FAIRE,
    EN_COURS,
    TERMINEE,
    NON_REALISEE
}
