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
public class Benne extends RessourceMaterielle {

    /** Indexed: BenneRepository.findByCapaciteGreaterThanEqual (range queries still benefit). */
    @Indexed
    private Double capacite;
}
