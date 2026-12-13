package com.oliveconnect.entity.pressoirs;

import java.time.LocalDateTime;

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

    /** RP08/RP09: daily processing capacity, in kg per day. */
    private Double capaciteTotale;

    /** RP08: optional note shown to the responsables collecte (e.g. "une ligne en maintenance jusqu'au 15"). */
    private String commentaireCapacite;

    private LocalDateTime dateMiseAJourCapacite;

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
