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
public class Tracteur extends RessourceMaterielle {

    /** Each plate is physically unique, so the index enforces it too. */
    @Indexed(unique = true)
    private String immatriculation;
}
