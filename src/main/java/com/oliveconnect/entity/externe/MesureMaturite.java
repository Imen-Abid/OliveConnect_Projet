package com.oliveconnect.entity.externe;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.LocalDateTime;

/**
 * Compound index on (vergerId, dateMesure desc), same reasoning as
 * MesureMeteo above: RC08 "Prioriser les vergers" needs the latest reading
 * per verger, not just any reading, and index prefixing still serves plain
 * "vergerId = ?" lookups through this same index.
 */
@Document(collection = "mesures_maturite")
@CompoundIndex(name = "verger_dateMesure_idx", def = "{'vergerId': 1, 'dateMesure': -1}")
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

    /** Verger this reading is about — the field RC07/RC08 actually query by. Covered by the compound index above. */
    private String vergerId;
}
