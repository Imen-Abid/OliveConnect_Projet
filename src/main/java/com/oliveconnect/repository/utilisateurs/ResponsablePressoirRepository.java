package com.oliveconnect.repository.utilisateurs;

import com.oliveconnect.entity.utilisateurs.ResponsablePressoir;
import org.springframework.data.mongodb.repository.MongoRepository;

public interface ResponsablePressoirRepository extends MongoRepository<ResponsablePressoir, String> {
}
