package com.oliveconnect.entity.externe;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

/**
 * The diagram re-lists "id" and "type" on this class even though SourceExterne
 * already declares both — almost certainly a drafting artifact, not a
 * deliberate field shadow (re-declaring a superclass field name in Java is
 * legal but a well-known footgun: it creates two separate storage slots under
 * one name instead of overriding anything). Treated as inherited, same as
 * every other entity subclass in this project; only "localisation" is
 * genuinely new here.
 *
 * "localisation" is kept as a plain String (e.g. "Verger Nord"), unlike
 * Verger.localisation — this is a descriptive label, not a coordinate pair,
 * and nothing needs to geo-query capteurs.
 */
@Document(collection = "sources_externes")
@Getter
@Setter
@NoArgsConstructor
public class CapteurMaturite extends SourceExterne {

    /** Indexed: CapteurMaturiteRepository.findByLocalisation (still a text label, not geo -- see step 6). */
    @Indexed
    private String localisation;
}
