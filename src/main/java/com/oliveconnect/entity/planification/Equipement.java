package com.oliveconnect.entity.planification;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

@Document(collection = "ressources")
@Getter
@Setter
@NoArgsConstructor
public class Equipement extends RessourceMaterielle {

    /** e.g. "filet", "vibrateur" — free-form per the diagram, distinct from typeMateriel. */
    @Indexed
    private String type;
}
