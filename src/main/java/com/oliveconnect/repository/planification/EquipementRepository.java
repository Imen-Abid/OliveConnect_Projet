package com.oliveconnect.repository.planification;

import com.oliveconnect.entity.planification.Equipement;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;

public interface EquipementRepository extends MongoRepository<Equipement, String> {

    /** e.g. "filet" vs "vibrateur" (RL05 "Gérer le matériel agricole"). */
    List<Equipement> findByType(String type);
}
