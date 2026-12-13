package com.oliveconnect.controller.planification;

import com.oliveconnect.entity.enums.StatutTournee;
import com.oliveconnect.entity.planification.Tournee;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * quantiteTotale is the planned quantity until the chef d'équipe records the
 * collected one (CE07); quantiteEstimee keeps the planned one (null on old
 * tournées). chefEquipeNom is only filled on the ResponsableCollecte's lists.
 */
public record TourneeReponse(
        String id, LocalDate datePrevue, StatutTournee statutTournee,
        Double quantiteTotale, String chefEquipeId, List<String> demandeIds,
        Double quantiteEstimee, LocalDateTime dateDemarrage, LocalDateTime dateCloture, String chefEquipeNom,
        String pressoirId) {

    public static TourneeReponse depuis(Tournee tournee) {
        return depuis(tournee, null);
    }

    public static TourneeReponse depuis(Tournee tournee, String chefEquipeNom) {
        return new TourneeReponse(tournee.getId(), tournee.getDatePrevue(), tournee.getStatutTournee(),
                tournee.getQuantiteTotale(), tournee.getChefEquipeId(), tournee.getDemandeIds(),
                tournee.getQuantiteEstimee(), tournee.getDateDemarrage(), tournee.getDateCloture(), chefEquipeNom,
                tournee.getPressoirId());
    }
}
