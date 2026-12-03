package com.oliveconnect.repository.pressoirs;

import com.oliveconnect.entity.enums.StatutPressoir;
import com.oliveconnect.entity.pressoirs.Pressoir;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;
import java.util.Optional;

public interface PressoirRepository extends MongoRepository<Pressoir, String> {

    /** Backs RP01 "Accéder à l'espace du pressoir" -- a responsable's own pressoir. Optional, matching the unique 1-1 index. */
    Optional<Pressoir> findByResponsableId(String responsableId);

    /** Which pressoirs currently have capacity -- used when a ResponsableCollecte plans tournees. */
    List<Pressoir> findByStatutPressoir(StatutPressoir statutPressoir);
}
