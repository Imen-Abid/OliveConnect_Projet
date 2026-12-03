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
public class Ouvrier extends Ressource {

    private String nom;

    private String prenom;

    @Indexed
    private String role;

    @Indexed
    private Boolean disponibilite;
}
