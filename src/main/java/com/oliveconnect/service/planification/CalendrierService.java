package com.oliveconnect.service.planification;

import com.oliveconnect.entity.enums.StatutAffectation;
import com.oliveconnect.entity.planification.Affectation;
import com.oliveconnect.entity.planification.Ressource;
import com.oliveconnect.entity.planification.Tournee;
import com.oliveconnect.entity.utilisateurs.Utilisateur;
import com.oliveconnect.entity.vergers.DemandeRecolte;
import com.oliveconnect.entity.vergers.Verger;
import com.oliveconnect.exception.RequeteInvalideException;
import com.oliveconnect.repository.planification.AffectationRepository;
import com.oliveconnect.repository.planification.RessourceRepository;
import com.oliveconnect.repository.planification.TourneeRepository;
import com.oliveconnect.repository.utilisateurs.UtilisateurRepository;
import com.oliveconnect.repository.vergers.DemandeRecolteRepository;
import com.oliveconnect.repository.vergers.VergerRepository;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * RL06 "Consulter le calendrier des tournées": the tournées of a period with
 * what the logistique needs to equip them -- chef d'équipe, vergers, planned
 * quantity and the resources already assigned. A fixed number of queries
 * whatever the number of tournées.
 */
@Service
public class CalendrierService {

    static final int JOURS_MAX = 62;

    private final TourneeRepository tourneeRepository;
    private final AffectationRepository affectationRepository;
    private final RessourceRepository ressourceRepository;
    private final DemandeRecolteRepository demandeRecolteRepository;
    private final VergerRepository vergerRepository;
    private final UtilisateurRepository utilisateurRepository;

    public CalendrierService(TourneeRepository tourneeRepository, AffectationRepository affectationRepository,
                             RessourceRepository ressourceRepository, DemandeRecolteRepository demandeRecolteRepository,
                             VergerRepository vergerRepository, UtilisateurRepository utilisateurRepository) {
        this.tourneeRepository = tourneeRepository;
        this.affectationRepository = affectationRepository;
        this.ressourceRepository = ressourceRepository;
        this.demandeRecolteRepository = demandeRecolteRepository;
        this.vergerRepository = vergerRepository;
        this.utilisateurRepository = utilisateurRepository;
    }

    public record TourneeCalendrier(Tournee tournee, String chefEquipeNom, List<String> vergers,
                                    List<SuiviTourneeService.RessourceAffectee> ressources) {
    }

    /** Tournées from debut to fin, both included; cancelled affectations are left out. */
    public List<TourneeCalendrier> calendrier(LocalDate debut, LocalDate fin) {
        if (debut == null || fin == null || fin.isBefore(debut)) {
            throw new RequeteInvalideException("Période invalide : la date de fin doit suivre la date de début.");
        }
        if (ChronoUnit.DAYS.between(debut, fin) >= JOURS_MAX) {
            throw new RequeteInvalideException("Période trop longue : " + JOURS_MAX + " jours au plus.");
        }
        List<Tournee> tournees = tourneeRepository.findEntreDates(debut, fin);
        if (tournees.isEmpty()) {
            return List.of();
        }

        Map<String, List<Affectation>> affectations = affectationRepository
                .findByTourneeIdIn(tournees.stream().map(Tournee::getId).toList()).stream()
                .filter(a -> a.getStatutAffectation() != StatutAffectation.ANNULEE)
                .collect(Collectors.groupingBy(Affectation::getTourneeId));
        Map<String, Ressource> ressources = ressourceRepository.findAllById(affectations.values().stream()
                        .flatMap(List::stream).map(Affectation::getRessourceId).collect(Collectors.toSet())).stream()
                .collect(Collectors.toMap(Ressource::getId, Function.identity()));

        Map<String, DemandeRecolte> demandes = demandeRecolteRepository.findAllById(tournees.stream()
                        .flatMap(t -> t.getDemandeIds().stream()).collect(Collectors.toSet())).stream()
                .collect(Collectors.toMap(DemandeRecolte::getId, Function.identity()));
        Map<String, String> vergers = vergerRepository.findAllById(demandes.values().stream()
                        .map(DemandeRecolte::getVergerId).collect(Collectors.toSet())).stream()
                .collect(Collectors.toMap(Verger::getId, Verger::getNom));
        Map<String, String> chefs = utilisateurRepository.findAllById(tournees.stream()
                        .map(Tournee::getChefEquipeId).filter(Objects::nonNull).collect(Collectors.toSet())).stream()
                .collect(Collectors.toMap(Utilisateur::getId, u -> (u.getPrenom() + " " + u.getNom()).trim()));

        return tournees.stream().map(t -> new TourneeCalendrier(t, chefs.get(t.getChefEquipeId()),
                t.getDemandeIds().stream().map(demandes::get).filter(Objects::nonNull)
                        .map(d -> vergers.getOrDefault(d.getVergerId(), d.getVergerId())).toList(),
                affectations.getOrDefault(t.getId(), List.of()).stream()
                        .map(a -> new SuiviTourneeService.RessourceAffectee(a, ressources.get(a.getRessourceId()))).toList()))
                .toList();
    }
}
