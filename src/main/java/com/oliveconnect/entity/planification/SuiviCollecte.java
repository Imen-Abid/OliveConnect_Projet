package com.oliveconnect.entity.planification;

import com.oliveconnect.entity.enums.StatutCollecte;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * Progress of one demande (one verger) inside a tournée, embedded in the
 * Tournee document (CE06 "Mettre à jour l'avancement", CE08 "Mettre à jour le
 * statut du verger"). Embedded, not a collection: it is only ever read and
 * written together with its tournée, and the tournée's @Version then guards it.
 */
@Getter
@Setter
@NoArgsConstructor
public class SuiviCollecte {

    private String demandeId;

    private StatutCollecte statut = StatutCollecte.A_FAIRE;

    /** Collected on this verger (CE07); the tournée's quantiteTotale is the sum. */
    private Double quantiteRecoltee;

    private LocalDateTime dateDebut;

    private LocalDateTime dateFin;

    /** The chef's remark when finishing, or the reason it was not collected. */
    private String commentaire;

    public SuiviCollecte(String demandeId) {
        this.demandeId = demandeId;
    }
}
