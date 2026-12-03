package com.oliveconnect.controller.externe;

import com.oliveconnect.entity.externe.MesureMaturite;

import java.time.LocalDateTime;

public record MesureMaturiteReponse(String id, Double indiceMaturite, LocalDateTime dateMesure, String capteurId, String vergerId) {

    public static MesureMaturiteReponse depuis(MesureMaturite mesure) {
        return new MesureMaturiteReponse(mesure.getId(), mesure.getIndiceMaturite(), mesure.getDateMesure(),
                mesure.getCapteurId(), mesure.getVergerId());
    }
}
