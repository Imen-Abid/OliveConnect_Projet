package com.oliveconnect.controller.planification;

import com.oliveconnect.entity.enums.StatutIncident;
import com.oliveconnect.entity.planification.Incident;

import java.time.LocalDateTime;

public record IncidentReponse(
        String id, String description, LocalDateTime dateIncident, String gravite,
        StatutIncident statutIncident, String tourneeId, String chefEquipeId) {

    public static IncidentReponse depuis(Incident incident) {
        return new IncidentReponse(incident.getId(), incident.getDescription(), incident.getDateIncident(),
                incident.getGravite(), incident.getStatutIncident(), incident.getTourneeId(), incident.getChefEquipeId());
    }
}
