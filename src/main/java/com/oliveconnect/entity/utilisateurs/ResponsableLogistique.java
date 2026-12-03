package com.oliveconnect.entity.utilisateurs;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.springframework.data.mongodb.core.mapping.Document;

/** No extra fields in the diagram: this profile only adds behaviour (future Service layer). */
@Document(collection = "utilisateurs")
@Getter
@Setter
@NoArgsConstructor
public class ResponsableLogistique extends Utilisateur {
}
