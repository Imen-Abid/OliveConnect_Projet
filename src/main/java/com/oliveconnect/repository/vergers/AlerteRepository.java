package com.oliveconnect.repository.vergers;

import com.oliveconnect.entity.enums.StatutAlerte;
import com.oliveconnect.entity.enums.TypeAlerte;
import com.oliveconnect.entity.vergers.Alerte;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;

public interface AlerteRepository extends MongoRepository<Alerte, String> {

    /** Backs RC06 "Traiter les alertes terrain" (e.g. list everything NOUVELLE). */
    List<Alerte> findByStatutAlerte(StatutAlerte statutAlerte);

    List<Alerte> findByVergerId(String vergerId);

    List<Alerte> findByResponsableCollecteId(String responsableCollecteId);

    /**
     * Added after a review: ImportService's "is there already an open
     * MATURITE alerte for this verger" dedup check used to fetch
     * findByVergerId(...) (the verger's WHOLE alert history) and filter in
     * Java. One targeted exists-check does the same job without loading
     * an ever-growing list on every periodic import.
     */
    boolean existsByVergerIdAndTypeAlerteAndStatutAlerteNot(String vergerId, TypeAlerte typeAlerte, StatutAlerte statutAlerte);
}
