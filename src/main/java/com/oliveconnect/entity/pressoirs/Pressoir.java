package com.oliveconnect.entity.pressoirs;

import com.oliveconnect.entity.enums.StatutPressoir;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Version;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

@Document(collection = "pressoirs")
@Getter
@Setter
@NoArgsConstructor
public class Pressoir {

    @Id
    private String id;

    private String nom;

    /** Short label (e.g. city/region) — distinct from the full street "adresse" below. */
    private String location;

    private String adresse;

    private Double capaciteTotale;

    /** Indexed: PressoirRepository.findByStatutPressoir -- RC checking which pressoirs have capacity. */
    @Indexed
    private StatutPressoir statutPressoir;

    /** Strict 1-1 in the diagram: each pressoir has exactly one managing ResponsablePressoir. */
    @Indexed(unique = true)
    private String responsableId;

    /** Optimistic lock: capaciteTotale/statutPressoir can be updated from two places at once. */
    @Version
    private Long version;
}
