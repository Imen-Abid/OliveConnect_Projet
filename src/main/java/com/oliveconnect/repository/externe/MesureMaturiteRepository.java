package com.oliveconnect.repository.externe;

import com.oliveconnect.entity.externe.MesureMaturite;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface MesureMaturiteRepository extends MongoRepository<MesureMaturite, String> {

    /** A capteur's 100 latest readings, newest first (supervision view, same order as the météo history). */
    List<MesureMaturite> findTop100ByCapteurIdOrderByDateMesureDesc(String capteurId);

    /** The simulated feed continues from this capteur's last reading on this verger. */
    Optional<MesureMaturite> findFirstByCapteurIdAndVergerIdOrderByDateMesureDesc(String capteurId, String vergerId);

    List<MesureMaturite> findByVergerId(String vergerId);

    /** Backs RC08 "Prioriser les vergers" -- the current maturity level, not the full history. */
    Optional<MesureMaturite> findFirstByVergerIdOrderByDateMesureDesc(String vergerId);

    /** Added after a review: same exists-check fix as MesureMeteoRepository, for ImportService's dedup check. */
    boolean existsByCapteurIdAndDateMesure(String capteurId, LocalDateTime dateMesure);
}
