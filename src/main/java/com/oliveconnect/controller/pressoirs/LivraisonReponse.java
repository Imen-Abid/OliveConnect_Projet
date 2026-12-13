package com.oliveconnect.controller.pressoirs;

import com.oliveconnect.entity.enums.StatutCollecte;
import com.oliveconnect.entity.enums.StatutTournee;
import com.oliveconnect.service.pressoirs.CapacitePressoirService;
import com.oliveconnect.service.pressoirs.LivraisonService;

import java.time.LocalDate;
import java.util.List;

/**
 * RP02/RP04: a tournée heading to the pressoir. quantiteAnnoncee: collected
 * quantity once known, else the estimate. receptionnable: it can be received now
 * (on its way or finished). sansPressoir: planned before destinations existed.
 */
public record LivraisonReponse(String tourneeId, LocalDate datePrevue, StatutTournee statutTournee, String chefEquipeNom,
                               Double quantiteEstimee, double quantiteAnnoncee, boolean receptionnable, boolean sansPressoir,
                               List<Collecte> collectes) {

    public record Collecte(String demandeId, String vergerId, String vergerNom, String agriculteurNom,
                           Double quantiteEstimee, Double quantiteRecoltee, StatutCollecte statut, Double poidsNet) {

        static Collecte depuis(LivraisonService.CollecteLivree c) {
            return new Collecte(c.demandeId(), c.vergerId(), c.vergerNom(), c.agriculteurNom(), c.quantiteEstimee(),
                    c.quantiteRecoltee(), c.statut(), c.poidsNet());
        }
    }

    public static LivraisonReponse depuis(LivraisonService.Livraison l) {
        var t = l.tournee();
        return new LivraisonReponse(t.getId(), t.getDatePrevue(), t.getStatutTournee(), l.chefEquipeNom(),
                t.getQuantiteEstimee() != null ? t.getQuantiteEstimee() : t.getQuantiteTotale(),
                CapacitePressoirService.quantiteAnnoncee(t), l.receptionnable(), l.sansPressoir(),
                l.collectes().stream().map(Collecte::depuis).toList());
    }
}
