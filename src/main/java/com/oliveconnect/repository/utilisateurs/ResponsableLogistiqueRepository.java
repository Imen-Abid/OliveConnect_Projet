package com.oliveconnect.repository.utilisateurs;

import com.oliveconnect.entity.utilisateurs.ResponsableLogistique;
import org.springframework.data.mongodb.repository.MongoRepository;

public interface ResponsableLogistiqueRepository extends MongoRepository<ResponsableLogistique, String> {
}
