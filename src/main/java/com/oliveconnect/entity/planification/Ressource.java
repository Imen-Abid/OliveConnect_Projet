package com.oliveconnect.entity.planification;

import com.oliveconnect.entity.enums.StatutRessource;
import com.oliveconnect.entity.enums.TypeRessource;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

/**
 * Base type for every allocatable resource (workers and material alike),
 * all stored in one "ressources" collection — same single-collection,
 * _class-discriminated pattern used for Utilisateur in step 2.
 */
@Document(collection = "ressources")
@Getter
@Setter
@NoArgsConstructor
public abstract class Ressource {

    @Id
    private String id;

    private String reference;

    private TypeRessource typeRessource;

    private StatutRessource statutRessource;

    private String description;
}
