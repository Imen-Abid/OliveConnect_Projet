package com.oliveconnect.controller.externe;

import com.oliveconnect.entity.externe.SystemePressoir;

public record SystemePressoirReponse(String id, String nom, String type, String format, String adresse) {

    public static SystemePressoirReponse depuis(SystemePressoir systeme) {
        return new SystemePressoirReponse(systeme.getId(), systeme.getNom(), systeme.getType(), systeme.getFormat(), systeme.getAdresse());
    }
}
