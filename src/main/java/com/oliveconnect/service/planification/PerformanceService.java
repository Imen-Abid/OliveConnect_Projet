package com.oliveconnect.service.planification;

import com.oliveconnect.entity.enums.StatutAffectation;
import com.oliveconnect.entity.enums.StatutTournee;
import com.oliveconnect.entity.planification.Affectation;
import com.oliveconnect.entity.planification.Benne;
import com.oliveconnect.entity.planification.Ressource;
import com.oliveconnect.entity.planification.Tournee;
import com.oliveconnect.entity.vergers.DemandeRecolte;
import com.oliveconnect.repository.planification.AffectationRepository;
import com.oliveconnect.repository.planification.IncidentRepository;
import com.oliveconnect.repository.planification.RessourceRepository;
import com.oliveconnect.repository.planification.TourneeRepository;
import com.oliveconnect.repository.vergers.DemandeRecolteRepository;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.OptionalDouble;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * RC14 "Consulter les performances": rendements, délais et taux de remplissage
 * des bennes, computed from finished (TERMINEE) tournées.
 *
 * - Rendement: quantity collected / quantity planned (the demandes' estimates).
 * - Délais: start delay (start day vs planned day), duration (start -> close),
 *   and the agriculteur's wait (demande date -> collection day).
 * - Taux de remplissage: quantity collected / total capacity of the bennes
 *   affected to the tournée.
 *
 * Every figure is null when the data behind it doesn't exist (e.g. tournées
 * closed before start/close times were recorded, or with no benne affected),
 * rather than a misleading 0.
 */
@Service
public class PerformanceService {

    private final TourneeRepository tourneeRepository;
    private final DemandeRecolteRepository demandeRecolteRepository;
    private final AffectationRepository affectationRepository;
    private final RessourceRepository ressourceRepository;
    private final IncidentRepository incidentRepository;

    public PerformanceService(TourneeRepository tourneeRepository, DemandeRecolteRepository demandeRecolteRepository,
                              AffectationRepository affectationRepository, RessourceRepository ressourceRepository,
                              IncidentRepository incidentRepository) {
        this.tourneeRepository = tourneeRepository;
        this.demandeRecolteRepository = demandeRecolteRepository;
        this.affectationRepository = affectationRepository;
        this.ressourceRepository = ressourceRepository;
        this.incidentRepository = incidentRepository;
    }

    public record PerformanceTournee(Tournee tournee, Double quantiteEstimee, Double quantiteCollectee, Double rendement,
                                     Long retardDemarrageJours, Double dureeHeures, Double delaiAttenteJours,
                                     Double capaciteBennes, Double tauxRemplissage, int incidents) {
    }

    public record Bilan(int tourneesTerminees, int tourneesEnCours, int tourneesPlanifiees, int tourneesAnnulees,
                        double quantiteCollectee, Double rendementMoyen, Double retardDemarrageMoyenJours,
                        Double dureeMoyenneHeures, Double delaiAttenteMoyenJours, Double tauxRemplissageMoyen,
                        int incidents, List<PerformanceTournee> tournees) {
    }

    public Bilan calculer() {
        List<Tournee> terminees = tourneeRepository.findByStatutTournee(StatutTournee.TERMINEE);
        List<PerformanceTournee> lignes = new ArrayList<>();
        for (Tournee tournee : terminees) {
            lignes.add(evaluer(tournee));
        }
        lignes.sort(Comparator.comparing((PerformanceTournee p) -> p.tournee().getDatePrevue(),
                Comparator.nullsLast(Comparator.reverseOrder())));

        return new Bilan(
                terminees.size(),
                tourneeRepository.findByStatutTournee(StatutTournee.EN_COURS).size(),
                tourneeRepository.findByStatutTournee(StatutTournee.PLANIFIEE).size(),
                tourneeRepository.findByStatutTournee(StatutTournee.ANNULEE).size(),
                lignes.stream().map(PerformanceTournee::quantiteCollectee).filter(Objects::nonNull).mapToDouble(Double::doubleValue).sum(),
                moyenne(lignes, PerformanceTournee::rendement),
                moyenne(lignes, p -> p.retardDemarrageJours() == null ? null : p.retardDemarrageJours().doubleValue()),
                moyenne(lignes, PerformanceTournee::dureeHeures),
                moyenne(lignes, PerformanceTournee::delaiAttenteJours),
                moyenne(lignes, PerformanceTournee::tauxRemplissage),
                lignes.stream().mapToInt(PerformanceTournee::incidents).sum(),
                lignes);
    }

    PerformanceTournee evaluer(Tournee tournee) {
        List<DemandeRecolte> demandes = demandeRecolteRepository.findAllById(tournee.getDemandeIds());

        Double estimee = tournee.getQuantiteEstimee();
        if (estimee == null) {
            // Tournées planned before quantiteEstimee existed: rebuild it from the demandes.
            estimee = demandes.stream().map(DemandeRecolte::getQuantiteEstimee).filter(Objects::nonNull)
                    .mapToDouble(Double::doubleValue).sum();
        }
        Double collectee = tournee.getQuantiteTotale();
        Double rendement = ratio(collectee, estimee);

        Long retard = tournee.getDateDemarrage() == null || tournee.getDatePrevue() == null ? null
                : ChronoUnit.DAYS.between(tournee.getDatePrevue(), tournee.getDateDemarrage().toLocalDate());
        Double duree = tournee.getDateDemarrage() == null || tournee.getDateCloture() == null ? null
                : arrondir(Duration.between(tournee.getDateDemarrage(), tournee.getDateCloture()).toMinutes() / 60.0);

        LocalDate jourCollecte = tournee.getDateCloture() != null ? tournee.getDateCloture().toLocalDate() : tournee.getDatePrevue();
        OptionalDouble attente = demandes.stream()
                .filter(d -> d.getDateDemande() != null && jourCollecte != null)
                .mapToLong(d -> ChronoUnit.DAYS.between(d.getDateDemande(), jourCollecte))
                .average();

        Double capacite = capaciteBennes(tournee.getId());
        return new PerformanceTournee(tournee, estimee, collectee, rendement, retard, duree,
                attente.isPresent() ? arrondir(attente.getAsDouble()) : null,
                capacite, ratio(collectee, capacite), incidentRepository.findByTourneeId(tournee.getId()).size());
    }

    /** Total capacity of the bennes affected to the tournée (cancelled affectations excluded); null if none. */
    private Double capaciteBennes(String tourneeId) {
        List<Affectation> affectations = affectationRepository.findByTourneeId(tourneeId).stream()
                .filter(a -> a.getStatutAffectation() != StatutAffectation.ANNULEE)
                .toList();
        if (affectations.isEmpty()) {
            return null;
        }
        Map<String, Ressource> ressources = new HashMap<>();
        ressourceRepository.findAllById(affectations.stream().map(Affectation::getRessourceId).collect(Collectors.toSet()))
                .forEach(r -> ressources.put(r.getId(), r));
        double total = affectations.stream()
                .map(a -> ressources.get(a.getRessourceId()))
                .filter(r -> r instanceof Benne)
                .map(r -> ((Benne) r).getCapacite())
                .filter(Objects::nonNull)
                .mapToDouble(Double::doubleValue).sum();
        return total > 0 ? total : null;
    }

    /** a / b in percent, one decimal; null when either is missing or b is 0. */
    private static Double ratio(Double a, Double b) {
        return a == null || b == null || b == 0 ? null : arrondir(a / b * 100);
    }

    private static Double moyenne(List<PerformanceTournee> lignes, Function<PerformanceTournee, Double> valeur) {
        OptionalDouble m = lignes.stream().map(valeur).filter(Objects::nonNull).mapToDouble(Double::doubleValue).average();
        return m.isPresent() ? arrondir(m.getAsDouble()) : null;
    }

    private static double arrondir(double v) {
        return Math.round(v * 10) / 10.0;
    }
}
