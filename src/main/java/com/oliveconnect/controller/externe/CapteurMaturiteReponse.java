package com.oliveconnect.controller.externe;

import com.oliveconnect.entity.externe.CapteurMaturite;

public record CapteurMaturiteReponse(String id, String nom, String type, String format, String localisation) {

    public static CapteurMaturiteReponse depuis(CapteurMaturite capteur) {
        return new CapteurMaturiteReponse(capteur.getId(), capteur.getNom(), capteur.getType(), capteur.getFormat(), capteur.getLocalisation());
    }
}
