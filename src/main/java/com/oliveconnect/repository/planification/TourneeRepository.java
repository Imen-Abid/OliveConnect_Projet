package com.oliveconnect.repository.planification;

import com.oliveconnect.entity.enums.StatutTournee;
import com.oliveconnect.entity.planification.Tournee;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.time.LocalDate;
import java.util.List;

public interface TourneeRepository extends MongoRepository<Tournee, String> {

    /** Backs CE02 "Consulter les tournées affectées" (a chef d'équipe's own tournees). */
    List<Tournee> findByChefEquipeId(String chefEquipeId);

    /** Backs RC13 "Consulter l'avancement" (e.g. all EN_COURS tournees). */
    List<Tournee> findByStatutTournee(StatutTournee statutTournee);

    /** Backs RL06 "Consulter le calendrier des tournées" (by day). */
    List<Tournee> findByDatePrevue(LocalDate datePrevue);
}
