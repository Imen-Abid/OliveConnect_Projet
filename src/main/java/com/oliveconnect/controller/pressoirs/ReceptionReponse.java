package com.oliveconnect.controller.pressoirs;

import com.oliveconnect.entity.enums.QualiteOlives;
import com.oliveconnect.entity.enums.StatutReception;
import com.oliveconnect.entity.pressoirs.Reception;
import com.oliveconnect.service.pressoirs.LivraisonService;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * datePrevue, chefEquipeNom and collectes (RP07: which vergers, whose, how much)
 * are only filled on the pressoir's history; null elsewhere.
 */
public record ReceptionReponse(
        String id, LocalDateTime dateReception, StatutReception statutReception, Double quantiteRecue,
        Double poidsBrut, Double poidsNet, Double indiceMaturite, Double tauxOlivesAbimees, Double tauxImpuretes,
        String observation, QualiteOlives qualiteGlobale, String pressoirId, String tourneeId,
        String responsablePressoirId, List<PeseeReponse> pesees, String motifRefus, Double quantiteAnnoncee,
        LocalDate datePrevue, String chefEquipeNom, List<LivraisonReponse.Collecte> collectes) {

    public static ReceptionReponse depuis(Reception reception) {
        return depuis(reception, null);
    }

    public static ReceptionReponse depuis(LivraisonService.Livraison livraison) {
        return depuis(livraison.reception(), livraison);
    }

    private static ReceptionReponse depuis(Reception reception, LivraisonService.Livraison l) {
        var t = l != null ? l.tournee() : null;
        return new ReceptionReponse(reception.getId(), reception.getDateReception(), reception.getStatutReception(),
                reception.getQuantiteRecue(), reception.getPoidsBrut(), reception.getPoidsNet(), reception.getIndiceMaturite(),
                reception.getTauxOlivesAbimees(), reception.getTauxImpuretes(), reception.getObservation(),
                reception.getQualiteGlobale(), reception.getPressoirId(), reception.getTourneeId(),
                reception.getResponsablePressoirId(), reception.getPesees().stream().map(PeseeReponse::depuis).toList(),
                reception.getMotifRefus(), reception.getQuantiteAnnoncee(),
                t != null ? t.getDatePrevue() : null, l != null ? l.chefEquipeNom() : null,
                l != null ? l.collectes().stream().map(LivraisonReponse.Collecte::depuis).toList() : null);
    }
}
