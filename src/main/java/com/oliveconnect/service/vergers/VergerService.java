package com.oliveconnect.service.vergers;

import com.oliveconnect.entity.enums.StatutVerger;
import com.oliveconnect.entity.vergers.Verger;
import com.oliveconnect.exception.AccesRefuseException;
import com.oliveconnect.exception.RessourceIntrouvableException;
import com.oliveconnect.repository.vergers.VergerRepository;
import org.springframework.data.geo.Distance;
import org.springframework.data.geo.Metrics;
import org.springframework.data.geo.Point;
import org.springframework.data.mongodb.core.geo.GeoJsonPoint;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * Note on V03/V04 "carte publique": this returns full Verger entities to
 * whoever calls it -- deciding which fields a Visitor is allowed to see
 * (vs. an authenticated Agriculteur/ResponsableCollecte) is a DTO/API-shape
 * concern for the Controller step, not something baked into the Service
 * layer. Not forgotten, just not this step's job.
 */
@Service
public class VergerService {

    private final VergerRepository vergerRepository;

    public VergerService(VergerRepository vergerRepository) {
        this.vergerRepository = vergerRepository;
    }

    public Verger declarerVerger(String agriculteurId, String nom, GeoJsonPoint localisation,
                                  Double superficie, Double rendementEstime) {
        Verger verger = new Verger();
        verger.setAgriculteurId(agriculteurId);
        verger.setNom(nom);
        verger.setLocalisation(localisation);
        verger.setSuperficie(superficie);
        verger.setRendementEstime(rendementEstime);
        verger.setStatutVerger(StatutVerger.DISPONIBLE);
        return vergerRepository.save(verger);
    }

    public List<Verger> listerMesVergers(String agriculteurId) {
        return vergerRepository.findByAgriculteurId(agriculteurId);
    }

    public Verger modifierVerger(String id, String agriculteurId, String nom, Double superficie, Double rendementEstime) {
        Verger verger = trouverOuEchouer(id);
        exigerProprietaire(verger, agriculteurId);
        verger.setNom(nom);
        verger.setSuperficie(superficie);
        verger.setRendementEstime(rendementEstime);
        return vergerRepository.save(verger);
    }

    /** Backs the "carte interactive vergers" feature (A04/V03/V04); uses the 2dsphere index via VergerRepository. */
    public List<Verger> rechercherParProximite(double longitude, double latitude, double rayonKm) {
        return vergerRepository.findByLocalisationNear(new Point(longitude, latitude), new Distance(rayonKm, Metrics.KILOMETERS));
    }

    public List<Verger> listerParStatut(StatutVerger statut) {
        return vergerRepository.findByStatutVerger(statut);
    }

    /** Called from other domains (e.g. a future TourneeService) as a tournee progresses -- not driven from within this one. */
    public Verger changerStatut(String id, StatutVerger nouveauStatut) {
        Verger verger = trouverOuEchouer(id);
        verger.setStatutVerger(nouveauStatut);
        return vergerRepository.save(verger);
    }

    private Verger trouverOuEchouer(String id) {
        return vergerRepository.findById(id)
                .orElseThrow(() -> new RessourceIntrouvableException("Verger introuvable: " + id));
    }

    private void exigerProprietaire(Verger verger, String agriculteurId) {
        if (!verger.getAgriculteurId().equals(agriculteurId)) {
            throw new AccesRefuseException("Ce verger n'appartient pas à cet agriculteur.");
        }
    }
}
