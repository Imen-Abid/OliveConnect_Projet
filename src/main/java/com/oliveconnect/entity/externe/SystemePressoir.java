package com.oliveconnect.entity.externe;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.springframework.data.mongodb.core.mapping.Document;

/** Diagram re-lists "id" here too — same drafting artifact as CapteurMaturite; treated as inherited. */
@Document(collection = "sources_externes")
@Getter
@Setter
@NoArgsConstructor
public class SystemePressoir extends SourceExterne {

    private String adresse;
}
