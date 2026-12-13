package com.oliveconnect.repository.planification;

import com.oliveconnect.entity.enums.StatutTournee;
import com.oliveconnect.entity.planification.Tournee;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.data.mongodb.repository.Query;

import java.time.LocalDate;
import java.util.List;

public interface TourneeRepository extends MongoRepository<Tournee, String> {

    /** Backs CE02 "Consulter les tournées affectées" (a chef d'équipe's own tournees). */
    List<Tournee> findByChefEquipeId(String chefEquipeId);

    /** Backs RC13 "Consulter l'avancement" (e.g. all EN_COURS tournees). */
    List<Tournee> findByStatutTournee(StatutTournee statutTournee);

    /** Backs RL06 "Consulter le calendrier des tournées" (by day). */
    List<Tournee> findByDatePrevue(LocalDate datePrevue);

    /**
     * RL06: the tournées of a period, both ends included. An explicit query
     * because Spring Data's "Between" excludes the bounds on MongoDB.
     */
    /** RP02: tournées delivering to a pressoir, by status. */
    List<Tournee> findByPressoirIdAndStatutTourneeIn(String pressoirId, java.util.Collection<StatutTournee> statuts);

    /** RP02: finished tournées planned before the destination pressoir existed. */
    List<Tournee> findByPressoirIdIsNullAndStatutTournee(StatutTournee statut);

    /** RP08: load of a pressoir over a period. */
    @Query(value = "{ 'pressoirId': ?0, 'datePrevue': { $gte: ?1, $lte: ?2 } }", sort = "{ 'datePrevue': 1 }")
    List<Tournee> findVersPressoirEntre(String pressoirId, LocalDate debut, LocalDate fin);

    @Query(value = "{ 'datePrevue': { $gte: ?0, $lte: ?1 } }", sort = "{ 'datePrevue': 1 }")
    List<Tournee> findEntreDates(LocalDate debut, LocalDate fin);
}
