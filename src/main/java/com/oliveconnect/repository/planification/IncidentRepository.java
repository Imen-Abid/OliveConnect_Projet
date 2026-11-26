package com.oliveconnect.repository.planification;

import com.oliveconnect.entity.enums.StatutIncident;
import com.oliveconnect.entity.planification.Incident;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;

public interface IncidentRepository extends MongoRepository<Incident, String> {

    List<Incident> findByTourneeId(String tourneeId);

    List<Incident> findByChefEquipeId(String chefEquipeId);

    /** Dashboard: open incidents still needing attention. */
    List<Incident> findByStatutIncident(StatutIncident statutIncident);
}
