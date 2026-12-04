package com.oliveconnect.entity.planification;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.springframework.data.mongodb.core.mapping.Document;

@Document(collection = "ressources")
@Getter
@Setter
@NoArgsConstructor
public class Tracteur extends RessourceMaterielle {

    /**
     * Each plate is physically unique, so the database enforces it too -- but
     * NOT with @Indexed(unique = true): tractors share the "ressources"
     * collection with bennes, ouvriers and équipements, which have no plate.
     * A plain unique index counts "no plate" as a value, so a second benne or
     * ouvrier was rejected as a duplicate. The right index (unique only among
     * documents that have a plate) is created by RessourceIndexInitializer.
     */
    private String immatriculation;
}
