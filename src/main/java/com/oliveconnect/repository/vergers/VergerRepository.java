package com.oliveconnect.repository.vergers;

import com.oliveconnect.entity.enums.StatutVerger;
import com.oliveconnect.entity.vergers.Verger;
import org.springframework.data.geo.Distance;
import org.springframework.data.geo.Point;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;

public interface VergerRepository extends MongoRepository<Verger, String> {

    List<Verger> findByAgriculteurId(String agriculteurId);

    /**
     * Added in step 16: the simulated external maturity feed references vergers by name, not by internal id.
     * A List, not an Optional: verger names are NOT unique (two agriculteurs can each own a "Verger Nord"),
     * and an Optional lookup crashed with "returned non unique result" as soon as a name was shared.
     * The caller decides what to do with 0, 1 or several matches.
     */
    List<Verger> findByNom(String nom);

    List<Verger> findByStatutVerger(StatutVerger statutVerger);

    /**
     * Backs the "carte interactive vergers" feature. Uses the 2dsphere index
     * on localisation (see Verger.java) so this stays fast regardless of how
     * many vergers exist, instead of scanning every document and computing
     * distance in application code — the spec's "map search under 10s" rule.
     */
    List<Verger> findByLocalisationNear(Point point, Distance distance);
}
