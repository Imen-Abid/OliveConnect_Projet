package com.oliveconnect.controller.planification;

import com.oliveconnect.service.planification.PerformanceService;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/** RC14 "Consulter les performances": totals and averages, then one row per finished tournée. Percentages are 0-100. */
public record PerformancesReponse(
        int tourneesTerminees, int tourneesEnCours, int tourneesPlanifiees, int tourneesAnnulees,
        double quantiteCollectee, Double rendementMoyen, Double retardDemarrageMoyenJours,
        Double dureeMoyenneHeures, Double delaiAttenteMoyenJours, Double tauxRemplissageMoyen,
        int incidents, List<Ligne> tournees) {

    public record Ligne(String tourneeId, LocalDate datePrevue, String chefEquipeId, String chefEquipeNom,
                        int demandes, Double quantiteEstimee, Double quantiteCollectee, Double rendement,
                        LocalDateTime dateDemarrage, LocalDateTime dateCloture, Long retardDemarrageJours,
                        Double dureeHeures, Double delaiAttenteJours, Double capaciteBennes, Double tauxRemplissage,
                        int incidents) {
    }

    public static PerformancesReponse depuis(PerformanceService.Bilan b, Map<String, String> nomsChefs) {
        List<Ligne> lignes = b.tournees().stream().map(p -> new Ligne(
                p.tournee().getId(), p.tournee().getDatePrevue(), p.tournee().getChefEquipeId(),
                nomsChefs.get(p.tournee().getChefEquipeId()), p.tournee().getDemandeIds().size(),
                p.quantiteEstimee(), p.quantiteCollectee(), p.rendement(),
                p.tournee().getDateDemarrage(), p.tournee().getDateCloture(), p.retardDemarrageJours(),
                p.dureeHeures(), p.delaiAttenteJours(), p.capaciteBennes(), p.tauxRemplissage(), p.incidents())).toList();
        return new PerformancesReponse(b.tourneesTerminees(), b.tourneesEnCours(), b.tourneesPlanifiees(), b.tourneesAnnulees(),
                b.quantiteCollectee(), b.rendementMoyen(), b.retardDemarrageMoyenJours(), b.dureeMoyenneHeures(),
                b.delaiAttenteMoyenJours(), b.tauxRemplissageMoyen(), b.incidents(), lignes);
    }
}
