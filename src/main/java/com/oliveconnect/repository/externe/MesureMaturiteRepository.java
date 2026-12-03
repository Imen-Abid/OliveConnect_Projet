package com.oliveconnect.repository.externe;

import com.oliveconnect.entity.externe.MesureMaturite;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface MesureMaturiteRepository extends MongoRepository<MesureMaturite, String> {

    List<MesureMaturite> findByCapteurId(String capteurId);

    List<MesureMaturite> findByVergerId(String vergerId);

    /** Backs RC08 "Prioriser les vergers" -- the current maturity level, not the full history. */
    Optional<MesureMaturite> findFirstByVergerIdOrderByDateMesureDesc(String vergerId);

    /** Added after a review: same exists-check fix as MesureMeteoRepository, for ImportService's dedup check. */
    boolean existsByCapteurIdAndDateMesure(String capteurId, LocalDateTime dateMesure);
}
