package com.oliveconnect.controller.externe;

import com.oliveconnect.entity.externe.MesureMeteo;

import java.time.LocalDateTime;

public record MesureMeteoReponse(String id, Double temperature, Double humidite, Double precipitation,
                                  LocalDateTime dateMesure, String sourceId) {

    public static MesureMeteoReponse depuis(MesureMeteo mesure) {
        return new MesureMeteoReponse(mesure.getId(), mesure.getTemperature(), mesure.getHumidite(),
                mesure.getPrecipitation(), mesure.getDateMesure(), mesure.getSourceId());
    }
}
