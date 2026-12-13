package com.oliveconnect.controller.planification;

import com.oliveconnect.entity.enums.StatutTournee;
import com.oliveconnect.entity.planification.Benne;
import com.oliveconnect.entity.planification.Tournee;
import com.oliveconnect.service.planification.CalendrierService;

import java.time.LocalDate;
import java.util.List;

/**
 * RL06: one tournée of the calendar with what equipping it needs.
 * capaciteBennes (assigned bennes, in kg) is compared with quantitePrevue.
 */
public record CalendrierTourneeReponse(
        String id, LocalDate datePrevue, StatutTournee statutTournee,
        String chefEquipeId, String chefEquipeNom, Double quantitePrevue, List<String> vergers,
        List<SuiviTourneeReponse.RessourceAffectee> ressources,
        int ouvriers, int tracteurs, int bennes, int equipements, double capaciteBennes) {

    public static CalendrierTourneeReponse depuis(CalendrierService.TourneeCalendrier c) {
        Tournee t = c.tournee();
        List<SuiviTourneeReponse.RessourceAffectee> ressources = c.ressources().stream().map(SuiviTourneeReponse::ressource).toList();
        double capacite = c.ressources().stream()
                .filter(r -> r.ressource() instanceof Benne b && b.getCapacite() != null)
                .mapToDouble(r -> ((Benne) r.ressource()).getCapacite()).sum();
        Double prevue = t.getQuantiteEstimee() != null ? t.getQuantiteEstimee() : t.getQuantiteTotale();
        return new CalendrierTourneeReponse(t.getId(), t.getDatePrevue(), t.getStatutTournee(), t.getChefEquipeId(),
                c.chefEquipeNom(), prevue, c.vergers(), ressources,
                compter(ressources, "OUVRIER"), compter(ressources, "TRACTEUR"), compter(ressources, "BENNE"),
                compter(ressources, "EQUIPEMENT"), capacite);
    }

    private static int compter(List<SuiviTourneeReponse.RessourceAffectee> ressources, String type) {
        return (int) ressources.stream().filter(r -> type.equals(r.type())).count();
    }
}
