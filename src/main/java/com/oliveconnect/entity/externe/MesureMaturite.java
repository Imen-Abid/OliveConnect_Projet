package com.oliveconnect.entity.externe;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.LocalDateTime;

@Document(collection = "mesures_maturite")
@Getter
@Setter
@NoArgsConstructor
public class MesureMaturite {

    @Id
    private String id;

    private Double indiceMaturite;

    private LocalDateTime dateMesure;

    /** CapteurMaturite that produced this reading. */
    @Indexed
    private String capteurId;

    /** Verger this reading is about — the field RC07/RC08 actually query by. */
    @Indexed
    private String vergerId;
}
