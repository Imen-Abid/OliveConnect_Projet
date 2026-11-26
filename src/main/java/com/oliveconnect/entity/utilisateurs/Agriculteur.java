package com.oliveconnect.entity.utilisateurs;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.springframework.data.mongodb.core.mapping.Document;

@Document(collection = "utilisateurs")
@Getter
@Setter
@NoArgsConstructor
public class Agriculteur extends Utilisateur {

    private String numeroAdherent;

    private String adresse;
}
