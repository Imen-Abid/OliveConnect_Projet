package com.oliveconnect.repository.planification;

import com.oliveconnect.entity.enums.StatutAffectation;
import com.oliveconnect.entity.planification.Affectation;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;

public interface AffectationRepository extends MongoRepository<Affectation, String> {

    /** Backs RC10/CE03 "Consulter les détails d'une tournée" (resources assigned to it). */
    List<Affectation> findByTourneeId(String tourneeId);

    /** "Is this resource already committed elsewhere" -- conflict checks before RL08/RL09/RL10 "Affecter les...". */
    List<Affectation> findByRessourceId(String ressourceId);

    List<Affectation> findByStatutAffectation(StatutAffectation statutAffectation);

    /** A resource's commitments still to honour (PLANIFIEE/EN_COURS): its status and RL11's impact list. */
    List<Affectation> findByRessourceIdAndStatutAffectationIn(String ressourceId, Collection<StatutAffectation> statuts);

    /** RL07 "Consulter la disponibilité des ressources" at a given date. */
    List<Affectation> findByDateAffectationAndStatutAffectationIn(LocalDate dateAffectation, Collection<StatutAffectation> statuts);

    /** RL06: the resources of every tournée of a calendar period in one query. */
    List<Affectation> findByTourneeIdIn(Collection<String> tourneeIds);
}
