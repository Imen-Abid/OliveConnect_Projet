package com.oliveconnect.entity.planification;

import com.oliveconnect.entity.enums.StatutMateriel;
import com.oliveconnect.entity.enums.TypeMateriel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

@Document(collection = "ressources")
@Getter
@Setter
@NoArgsConstructor
public abstract class RessourceMaterielle extends Ressource {

    @Indexed
    private TypeMateriel typeMateriel;

    @Indexed
    private StatutMateriel statutMateriel;
}
