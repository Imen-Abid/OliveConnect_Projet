package com.oliveconnect.repository.externe;

import com.oliveconnect.entity.externe.MesureMeteo;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface MesureMeteoRepository extends MongoRepository<MesureMeteo, String> {

    /** The 100 latest readings of a source, newest first -- uses the source_dateMesure_idx compound index. */
    List<MesureMeteo> findTop100BySourceIdOrderByDateMesureDesc(String sourceId);

    /** The single current reading for a source -- "First" limits the ordered query to one result. */
    Optional<MesureMeteo> findFirstBySourceIdOrderByDateMesureDesc(String sourceId);

    /**
     * Added after a review: ImportService's dedup check used to fetch
     * findBySourceIdOrderByDateMesureDesc(...) (the WHOLE history for that
     * source) and filter in Java, just to answer a yes/no question. An
     * indexed exists-check does the same job as one targeted query instead
     * of a growing in-memory scan every import cycle.
     */
    boolean existsBySourceIdAndDateMesure(String sourceId, LocalDateTime dateMesure);
}
