package com.oliveconnect.controller.pressoirs;

import com.oliveconnect.entity.enums.QualiteOlives;
import com.oliveconnect.entity.enums.StatutReception;
import com.oliveconnect.entity.pressoirs.Reception;

import java.time.LocalDateTime;
import java.util.List;

public record ReceptionReponse(
        String id, LocalDateTime dateReception, StatutReception statutReception, Double quantiteRecue,
        Double poidsBrut, Double poidsNet, Double indiceMaturite, Double tauxOlivesAbimees, Double tauxImpuretes,
        String observation, QualiteOlives qualiteGlobale, String pressoirId, String tourneeId,
        String responsablePressoirId, List<PeseeReponse> pesees) {

    public static ReceptionReponse depuis(Reception reception) {
        return new ReceptionReponse(reception.getId(), reception.getDateReception(), reception.getStatutReception(),
                reception.getQuantiteRecue(), reception.getPoidsBrut(), reception.getPoidsNet(), reception.getIndiceMaturite(),
                reception.getTauxOlivesAbimees(), reception.getTauxImpuretes(), reception.getObservation(),
                reception.getQualiteGlobale(), reception.getPressoirId(), reception.getTourneeId(),
                reception.getResponsablePressoirId(), reception.getPesees().stream().map(PeseeReponse::depuis).toList());
    }
}
