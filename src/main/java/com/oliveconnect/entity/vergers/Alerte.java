package com.oliveconnect.entity.vergers;

import com.oliveconnect.entity.enums.StatutAlerte;
import com.oliveconnect.entity.enums.TypeAlerte;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Version;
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

    private StatutAlerte statutAlerte;

    /** Verger this alert is about (location is read through the Verger, not duplicated here). */
    @Indexed
    private String vergerId;

    /** Null until a ResponsableCollecte takes ownership of it. */
    private String responsableCollecteId;

    /** Optimistic lock: two ResponsableCollecte racing to "traiter" the same alerte. */
    @Version
    private Long version;
}
