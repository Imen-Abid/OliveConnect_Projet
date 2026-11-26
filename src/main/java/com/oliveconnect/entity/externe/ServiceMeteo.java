package com.oliveconnect.entity.externe;

import com.oliveconnect.entity.enums.StatutService;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

@Document(collection = "sources_externes")
@Getter
@Setter
@NoArgsConstructor
public class ServiceMeteo extends SourceExterne {

    private String urlAPI;

    private String cleAPI;

    /** Indexed: ServiceMeteoRepository.findByStatut -- AD08 "Superviser le serveur". */
    @Indexed
    private StatutService statut;
}
