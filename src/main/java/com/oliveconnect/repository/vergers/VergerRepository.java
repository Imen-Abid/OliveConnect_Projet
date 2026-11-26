package com.oliveconnect.repository.vergers;

import com.oliveconnect.entity.enums.StatutVerger;
import com.oliveconnect.entity.vergers.Verger;
import org.springframework.data.geo.Distance;
import org.springframework.data.geo.Point;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;

public interface VergerRepository extends MongoRepository<Verger, String> {

    List<Verger> findByAgriculteurId(String agriculteurId);

    List<Verger> findByStatutVerger(StatutVerger statutVerger);

    /**
     * Backs the "carte interactive vergers" feature. Uses the 2dsphere index
     * on localisation (see Verger.java) so this stays fast regardless of how
     * many vergers exist, instead of scanning every document and computing
     * distance in application code — the spec's "map search under 10s" rule.
     */
    List<Verger> findByLocalisationNear(Point point, Distance distance);
}
