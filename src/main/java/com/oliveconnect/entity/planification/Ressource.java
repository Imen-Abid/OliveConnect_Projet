package com.oliveconnect.entity.planification;

import com.oliveconnect.entity.enums.StatutRessource;
import com.oliveconnect.entity.enums.TypeRessource;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Version;
import org.springframework.data.mongodb.core.index.Indexed;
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

    /** Indexed: RessourceRepository.findByTypeRessource. */
    @Indexed
    private TypeRessource typeRessource;

    /** Indexed: RessourceRepository.findByStatutRessource -- backs RC11/RL07 "disponibilités". */
    @Indexed
    private StatutRessource statutRessource;

    private String description;

    /**
     * RL11: why the resource is out of service (EN_MAINTENANCE matériel, or an
     * ouvrier with disponibilite = false). Null while it is in service.
     */
    private String motifIndisponibilite;

    /**
     * Optimistic lock: a tracteur/benne/ouvrier can be fought over by two
     * ResponsableLogistique affecting it to different tournees at the same
     * moment. Spring Data rejects the second save with an
     * OptimisticLockingFailureException instead of silently overwriting.
     */
    @Version
    private Long version;
}
