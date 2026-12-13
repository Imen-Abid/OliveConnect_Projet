package com.oliveconnect.repository.pressoirs;

import com.oliveconnect.entity.enums.StatutReception;
import com.oliveconnect.entity.pressoirs.Reception;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;
import java.util.Optional;

/**
 * No PeseeRepository alongside this one, on purpose: Pesee is an embedded
 * sub-document (Reception#pesees, see step 5), not its own @Document, so
 * Spring Data has no top-level collection to build a repository over. Every
 * Pesee is read and written as part of its owning Reception.
 */
public interface ReceptionRepository extends MongoRepository<Reception, String> {

    /** Backs RP07 "Consulter l'historique des réceptions" for a given pressoir. */
    List<Reception> findByPressoirId(String pressoirId);

    /** At most one per tournee -- matches the unique/sparse index on tourneeId. */
    Optional<Reception> findByTourneeId(String tourneeId);

    List<Reception> findByTourneeIdIn(java.util.Collection<String> tourneeIds);

    /** RP07/RP08/RP10: receptions of a pressoir over a period (bounds included). */
    @org.springframework.data.mongodb.repository.Query(value = "{ 'pressoirId': ?0, 'dateReception': { $gte: ?1, $lt: ?2 } }",
            sort = "{ 'dateReception': -1 }")
    List<Reception> findDuPressoirEntre(String pressoirId, java.time.LocalDateTime debut, java.time.LocalDateTime finExclue);

    /** Dashboard: receptions still "en attente de confirmation" (RP03). */
    List<Reception> findByStatutReception(StatutReception statutReception);

    /** Audit view: receptions a given ResponsablePressoir personally handled. */
    List<Reception> findByResponsablePressoirId(String responsablePressoirId);
}
