package com.oliveconnect.repository.utilisateurs;

import com.oliveconnect.entity.enums.StatutDemandeInscription;
import com.oliveconnect.entity.utilisateurs.DemandeInscription;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;
import java.util.Optional;

public interface DemandeInscriptionRepository extends MongoRepository<DemandeInscription, String> {

    Optional<DemandeInscription> findByEmail(String email);

    /** Feeds the Administrateur's "pending registrations" queue (statut = EN_ATTENTE). */
    List<DemandeInscription> findByStatut(StatutDemandeInscription statut);
}
