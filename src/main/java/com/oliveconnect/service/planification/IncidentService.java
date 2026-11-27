package com.oliveconnect.service.planification;

import com.oliveconnect.entity.enums.StatutIncident;
import com.oliveconnect.entity.planification.Incident;
import com.oliveconnect.entity.planification.Tournee;
import com.oliveconnect.exception.AccesRefuseException;
import com.oliveconnect.exception.ConflitMetierException;
import com.oliveconnect.exception.RessourceIntrouvableException;
import com.oliveconnect.repository.planification.IncidentRepository;
import com.oliveconnect.repository.planification.TourneeRepository;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;

/**
 * CE09 "Signaler un incident terrain". No notification wired here on
 * purpose -- same reasoning as new Alertes in step 13: there's no single,
 * well-defined addressee specified by the spec for a brand-new incident
 * (which ResponsableLogistique? every one of them?), so routing that
 * broadcast is left as a flagged gap rather than guessed at.
 */
@Service
public class IncidentService {

    private final IncidentRepository incidentRepository;
    private final TourneeRepository tourneeRepository;

    public IncidentService(IncidentRepository incidentRepository, TourneeRepository tourneeRepository) {
        this.incidentRepository = incidentRepository;
        this.tourneeRepository = tourneeRepository;
    }

    public Incident signaler(String tourneeId, String chefEquipeId, String description, String gravite) {
        Tournee tournee = tourneeRepository.findById(tourneeId)
                .orElseThrow(() -> new RessourceIntrouvableException("Tournée introuvable: " + tourneeId));
        if (!tournee.getChefEquipeId().equals(chefEquipeId)) {
            throw new AccesRefuseException("Cette tournée n'est pas dirigée par ce chef d'équipe.");
        }
        Incident incident = new Incident();
        incident.setTourneeId(tourneeId);
        incident.setChefEquipeId(chefEquipeId);
        incident.setDescription(description);
        incident.setGravite(gravite);
        incident.setDateIncident(LocalDateTime.now());
        incident.setStatutIncident(StatutIncident.OUVERT);
        return incidentRepository.save(incident);
    }

    public Incident resoudre(String id) {
        Incident incident = trouverOuEchouer(id);
        if (incident.getStatutIncident() == StatutIncident.RESOLU) {
            throw new ConflitMetierException("Cet incident est déjà résolu.");
        }
        incident.setStatutIncident(StatutIncident.RESOLU);
        return incidentRepository.save(incident);
    }

    public List<Incident> listerPourTournee(String tourneeId) {
        return incidentRepository.findByTourneeId(tourneeId);
    }

    /** Dashboard view: open incidents still needing attention. */
    public List<Incident> listerOuverts() {
        return incidentRepository.findByStatutIncident(StatutIncident.OUVERT);
    }

    private Incident trouverOuEchouer(String id) {
        return incidentRepository.findById(id)
                .orElseThrow(() -> new RessourceIntrouvableException("Incident introuvable: " + id));
    }
}
