package com.oliveconnect.entity.vergers;

import com.oliveconnect.entity.enums.StatutAlerte;
import com.oliveconnect.entity.enums.TypeAlerte;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Version;
import org.springframework.data.mongodb.core.geo.GeoJsonPoint;
import org.springframework.data.mongodb.core.index.GeoSpatialIndexType;
import org.springframework.data.mongodb.core.index.GeoSpatialIndexed;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.LocalDateTime;

@Document(collection = "alertes")
@Getter
@Setter
@NoArgsConstructor
public class Alerte {

    @Id
    private String id;

    private TypeAlerte typeAlerte;

    private String description;

    private LocalDateTime dateSignalement;

    /** Indexed: AlerteRepository.findByStatutAlerte backs RC06 "Traiter les alertes terrain". */
    @Indexed
    private StatutAlerte statutAlerte;

    /** Verger this alert is about. */
    @Indexed
    private String vergerId;

    /**
     * Optional precise spot the alert was reported from (spec A08:
     * "géolocalisation automatique proposée"). Nullable on purpose: a verger
     * can be large, and the agriculteur's device may not have a GPS fix, or
     * the alert may be filed from an office rather than the field. When
     * absent, the UI/service should fall back to the parent Verger's own
     * localisation (see Verger.java) rather than require this field.
     */
    @GeoSpatialIndexed(type = GeoSpatialIndexType.GEO_2DSPHERE)
    private GeoJsonPoint localisation;

    /** Null until a ResponsableCollecte takes ownership of it. Indexed: AlerteRepository.findByResponsableCollecteId. */
    @Indexed
    private String responsableCollecteId;

    /** Optimistic lock: two ResponsableCollecte racing to "traiter" the same alerte. */
    @Version
    private Long version;
}
