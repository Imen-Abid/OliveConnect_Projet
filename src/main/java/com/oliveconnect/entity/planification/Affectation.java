package com.oliveconnect.entity.planification;

import com.oliveconnect.entity.enums.StatutAffectation;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Version;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.LocalDate;

/**
 * Field kept as "idAffectation" (not "id") to match the diagram literally —
 * the @Id annotation is what maps it to Mongo's _id, the Java field name
 * doesn't matter for that.
 */
@Document(collection = "affectations")
@Getter
@Setter
@NoArgsConstructor
public class Affectation {

    @Id
    private String idAffectation;

    private LocalDate dateAffectation;

    /** Indexed: AffectationRepository.findByStatutAffectation. */
    @Indexed
    private StatutAffectation statutAffectation;

    private Double quantite;

    @Indexed
    private String tourneeId;

    @Indexed
    private String ressourceId;

    /** Optimistic lock: affecter()/liberer() racing on the same affectation. */
    @Version
    private Long version;
}
