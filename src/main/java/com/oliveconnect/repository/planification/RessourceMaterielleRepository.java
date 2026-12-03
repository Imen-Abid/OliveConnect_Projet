package com.oliveconnect.repository.planification;

import com.oliveconnect.entity.enums.StatutMateriel;
import com.oliveconnect.entity.enums.TypeMateriel;
import com.oliveconnect.entity.planification.RessourceMaterielle;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;

/**
 * Mid-level repository over the abstract RessourceMaterielle type -- the
 * three-level entity hierarchy (Ressource -> RessourceMaterielle ->
 * Tracteur/Benne/Equipement) gets a matching three-level repository
 * hierarchy. Spring Data's polymorphic type-filtering applies at every level:
 * this repository only ever sees material (never Ouvrier) documents, and the
 * concrete repositories below only ever see their own specific kind.
 */
public interface RessourceMaterielleRepository extends MongoRepository<RessourceMaterielle, String> {

    List<RessourceMaterielle> findByTypeMateriel(TypeMateriel typeMateriel);

    List<RessourceMaterielle> findByStatutMateriel(StatutMateriel statutMateriel);
}
