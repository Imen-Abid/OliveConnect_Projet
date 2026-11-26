package com.oliveconnect.repository.vergers;

import com.oliveconnect.entity.enums.StatutAlerte;
import com.oliveconnect.entity.vergers.Alerte;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;

public interface AlerteRepository extends MongoRepository<Alerte, String> {

    /** Backs RC06 "Traiter les alertes terrain" (e.g. list everything NOUVELLE). */
    List<Alerte> findByStatutAlerte(StatutAlerte statutAlerte);

    List<Alerte> findByVergerId(String vergerId);

    List<Alerte> findByResponsableCollecteId(String responsableCollecteId);
}
