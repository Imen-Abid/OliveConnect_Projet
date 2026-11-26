package com.oliveconnect.entity.externe;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.LocalDateTime;

/**
 * Compound index on (sourceId, dateMesure desc) instead of a single-field
 * one on sourceId -- same reasoning as Notification in step 8: every real
 * query here is "readings for this source, newest first" or "the single
 * latest reading for this source", and index prefixing means plain
 * "sourceId = ?" lookups are still served by this same index.
 */
@Document(collection = "mesures_meteo")
@CompoundIndex(name = "source_dateMesure_idx", def = "{'sourceId': 1, 'dateMesure': -1}")
@Getter
@Setter
@NoArgsConstructor
public class MesureMeteo {

    @Id
    private String id;

    private Double temperature;

    private Double humidite;

    private Double precipitation;

    private LocalDateTime dateMesure;

    /** ServiceMeteo that produced this reading (diagram: ServiceMeteo "1" --> "0..*" MesureMeteo : fournit). */
    private String sourceId;
}
