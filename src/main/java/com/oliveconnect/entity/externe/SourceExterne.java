package com.oliveconnect.entity.externe;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

/**
 * Base type for every simulated external data source, all stored in one
 * "sources_externes" collection via the same _class-discriminator pattern
 * used for Utilisateur (step 2) and Ressource (step 4).
 */
@Document(collection = "sources_externes")
@Getter
@Setter
@NoArgsConstructor
public abstract class SourceExterne {

    @Id
    private String id;

    /** Indexed: SourceExterneRepository.findByNom (admin config lookups, e.g. "OpenWeather"). */
    @Indexed
    private String nom;

    /** Plain String in the diagram — no SourceExterneType enum is declared for it. Indexed: findByType. */
    @Indexed
    private String type;

    private String format;
}
