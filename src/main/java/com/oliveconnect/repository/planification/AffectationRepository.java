package com.oliveconnect.repository.planification;

import com.oliveconnect.entity.enums.StatutAffectation;
import com.oliveconnect.entity.planification.Affectation;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;

public interface AffectationRepository extends MongoRepository<Affectation, String> {

    /** Backs RC10/CE03 "Consulter les détails d'une tournée" (resources assigned to it). */
    List<Affectation> findByTourneeId(String tourneeId);

    /** "Is this resource already committed elsewhere" -- conflict checks before RL08/RL09/RL10 "Affecter les...". */
    List<Affectation> findByRessourceId(String ressourceId);

    List<Affectation> findByStatutAffectation(StatutAffectation statutAffectation);
}
