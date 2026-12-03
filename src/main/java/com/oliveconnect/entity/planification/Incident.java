package com.oliveconnect.entity.planification;

import com.oliveconnect.entity.enums.StatutIncident;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.LocalDateTime;

@Document(collection = "incidents")
@Getter
@Setter
@NoArgsConstructor
public class Incident {

    @Id
    private String id;

    private String description;

    private LocalDateTime dateIncident;

    /** Plain String in the diagram (no severity enum declared there). */
    private String gravite;

    /** Indexed: IncidentRepository.findByStatutIncident -- "open incidents needing attention" dashboards. */
    @Indexed
    private StatutIncident statutIncident;

    @Indexed
    private String tourneeId;

    @Indexed
    private String chefEquipeId;
}
