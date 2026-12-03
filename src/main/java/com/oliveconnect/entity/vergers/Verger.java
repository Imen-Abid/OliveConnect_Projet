package com.oliveconnect.entity.vergers;

import com.oliveconnect.entity.enums.StatutVerger;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.geo.GeoJsonPoint;
import org.springframework.data.mongodb.core.index.GeoSpatialIndexType;
import org.springframework.data.mongodb.core.index.GeoSpatialIndexed;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

/**
 * Transformation rule vs. the UML diagram: "localisation" is modelled there as a
 * plain String, but it becomes a GeoJSON point here so MongoDB can answer
 * "vergers near this position" with a 2dsphere index instead of scanning every
 * document — required by the spec's "map search under 10 seconds" rule.
 */
@Document(collection = "vergers")
@Getter
@Setter
@NoArgsConstructor
public class Verger {

    @Id
    private String id;

    private String nom;

    @GeoSpatialIndexed(type = GeoSpatialIndexType.GEO_2DSPHERE)
    private GeoJsonPoint localisation;

    private Double superficie;

    private Double rendementEstime;

    /** Indexed: VergerRepository.findByStatutVerger backs RC08 "Prioriser les vergers". */
    @Indexed
    private StatutVerger statutVerger;

    /** Owning Agriculteur (Utilisateur#id). */
    @Indexed
    private String agriculteurId;
}
