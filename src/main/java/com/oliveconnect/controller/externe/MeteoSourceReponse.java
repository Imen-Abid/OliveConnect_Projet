package com.oliveconnect.controller.externe;

import com.oliveconnect.entity.enums.StatutService;
import com.oliveconnect.service.externe.ImportService;

/** RC07: one weather source and its latest reading (null if none yet). No URL or API key: not the RC's concern. */
public record MeteoSourceReponse(String sourceId, String sourceNom, StatutService statut, MesureMeteoReponse derniere) {

    public static MeteoSourceReponse depuis(ImportService.MeteoParSource m) {
        return new MeteoSourceReponse(m.source().getId(), m.source().getNom(), m.source().getStatut(),
                m.derniere() != null ? MesureMeteoReponse.depuis(m.derniere()) : null);
    }
}
