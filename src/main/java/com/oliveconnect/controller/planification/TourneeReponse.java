package com.oliveconnect.controller.planification;

import com.oliveconnect.entity.enums.StatutTournee;
import com.oliveconnect.entity.planification.Tournee;

import java.time.LocalDate;
import java.util.List;

public record TourneeReponse(
        String id, LocalDate datePrevue, StatutTournee statutTournee,
        Double quantiteTotale, String chefEquipeId, List<String> demandeIds) {

    public static TourneeReponse depuis(Tournee tournee) {
        return new TourneeReponse(tournee.getId(), tournee.getDatePrevue(), tournee.getStatutTournee(),
                tournee.getQuantiteTotale(), tournee.getChefEquipeId(), tournee.getDemandeIds());
    }
}
