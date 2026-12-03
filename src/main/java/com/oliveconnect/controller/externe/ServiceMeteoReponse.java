package com.oliveconnect.controller.externe;

import com.oliveconnect.entity.enums.StatutService;
import com.oliveconnect.entity.externe.ServiceMeteo;

/** cleAPI is deliberately excluded -- same reasoning as CompteReponse excluding motDePasse (step 18): a credential has no reason to round-trip over the wire just because the endpoint is admin-only. */
public record ServiceMeteoReponse(String id, String nom, String type, String format, String urlAPI, StatutService statut) {

    public static ServiceMeteoReponse depuis(ServiceMeteo service) {
        return new ServiceMeteoReponse(service.getId(), service.getNom(), service.getType(), service.getFormat(),
                service.getUrlAPI(), service.getStatut());
    }
}
