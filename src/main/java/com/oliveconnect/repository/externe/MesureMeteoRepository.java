package com.oliveconnect.repository.externe;

import com.oliveconnect.entity.externe.MesureMeteo;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;
import java.util.Optional;

public interface MesureMeteoRepository extends MongoRepository<MesureMeteo, String> {

    /** History for a source, newest first -- uses the source_dateMesure_idx compound index. */
    List<MesureMeteo> findBySourceIdOrderByDateMesureDesc(String sourceId);

    /** The single current reading for a source -- "First" limits the ordered query to one result. */
    Optional<MesureMeteo> findFirstBySourceIdOrderByDateMesureDesc(String sourceId);
}
