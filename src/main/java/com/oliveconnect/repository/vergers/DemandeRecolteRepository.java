package com.oliveconnect.repository.vergers;

import com.oliveconnect.entity.enums.StatutDemande;
import com.oliveconnect.entity.vergers.DemandeRecolte;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;

public interface DemandeRecolteRepository extends MongoRepository<DemandeRecolte, String> {

    List<DemandeRecolte> findByAgriculteurId(String agriculteurId);

    /** Backs RC02 "Consulter les demandes" (e.g. list everything EN_ATTENTE). */
    List<DemandeRecolte> findByStatutRecolte(StatutDemande statutRecolte);

    List<DemandeRecolte> findByVergerId(String vergerId);

    /** Direct lookup when a caller only has a tourneeId (e.g. from an Incident), without going through Tournee.demandeIds first. */
    List<DemandeRecolte> findByTourneeId(String tourneeId);

    /** RC10: validated demandes not yet grouped in any tournée (tourneeId null or absent). */
    List<DemandeRecolte> findByStatutRecolteAndTourneeIdIsNull(StatutDemande statutRecolte);

    /** RC08: the open demandes (en attente, or validated but not yet planned) of every verger. */
    List<DemandeRecolte> findByStatutRecolteIn(List<StatutDemande> statuts);
}
