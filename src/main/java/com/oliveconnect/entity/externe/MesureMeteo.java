package com.oliveconnect.entity.externe;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.LocalDateTime;

@Document(collection = "mesures_meteo")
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
    @Indexed
    private String sourceId;
}
