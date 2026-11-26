package com.oliveconnect.repository.utilisateurs;

import com.oliveconnect.entity.utilisateurs.ResponsableCollecte;
import org.springframework.data.mongodb.repository.MongoRepository;

/**
 * No extra query methods: this profile has no fields beyond Utilisateur's.
 * Exists so a future ResponsableCollecteService can depend on a correctly
 * typed, pre-filtered repository (e.g. findAll() for "which responsables are
 * available") instead of filtering UtilisateurRepository results by hand.
 */
public interface ResponsableCollecteRepository extends MongoRepository<ResponsableCollecte, String> {
}
