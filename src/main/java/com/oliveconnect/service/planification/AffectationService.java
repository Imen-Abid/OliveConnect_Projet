package com.oliveconnect.service.planification;

import com.oliveconnect.entity.enums.StatutAffectation;
import com.oliveconnect.entity.enums.StatutTournee;
import com.oliveconnect.entity.planification.Affectation;
import com.oliveconnect.entity.planification.Benne;
import com.oliveconnect.entity.planification.Ouvrier;
import com.oliveconnect.entity.planification.Ressource;
import com.oliveconnect.entity.planification.Tournee;
import com.oliveconnect.entity.planification.Tracteur;
import com.oliveconnect.entity.utilisateurs.ResponsableCollecte;
import com.oliveconnect.exception.ConflitMetierException;
import com.oliveconnect.exception.RequeteInvalideException;
import com.oliveconnect.exception.RessourceIntrouvableException;
import com.oliveconnect.repository.planification.AffectationRepository;
import com.oliveconnect.repository.planification.TourneeRepository;
import com.oliveconnect.repository.utilisateurs.UtilisateurRepository;
import com.oliveconnect.service.vergers.NotificationService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * RL07-RL11 and RC12: which resource works on which tournée, by date.
 *
 * A resource is booked for a day, not for ever: an affectation takes the
 * tournée's date, and the same tracteur can serve a tournée on Monday and
 * another on Tuesday. What is refused is two tournées on the same day, and
 * any resource out of service (RL11). statutRessource summarises it --
 * RESERVEE while the resource has an affectation still to honour, whatever
 * the date -- and is recomputed after every change.
 *
 * Every write touches an Affectation AND its Ressource, hence @Transactional:
 * a half-applied write would show a resource as free while it is booked.
 */
@Slf4j
@Service
public class AffectationService {

    /** Affectations still to honour: they book their resource for their date. */
    static final Set<StatutAffectation> ACTIVES = Set.of(StatutAffectation.PLANIFIEE, StatutAffectation.EN_COURS);

    private final AffectationRepository affectationRepository;
    private final TourneeRepository tourneeRepository;
    private final RessourceService ressourceService;
    private final UtilisateurRepository utilisateurRepository;
    private final NotificationService notificationService;

    public AffectationService(AffectationRepository affectationRepository, TourneeRepository tourneeRepository,
                              RessourceService ressourceService, UtilisateurRepository utilisateurRepository,
                              NotificationService notificationService) {
        this.affectationRepository = affectationRepository;
        this.tourneeRepository = tourneeRepository;
        this.ressourceService = ressourceService;
        this.utilisateurRepository = utilisateurRepository;
        this.notificationService = notificationService;
    }

    /** A resource on a given day: free, or why not (RL07). */
    public record DisponibiliteJour(Ressource ressource, boolean libre, String motif, Affectation affectation, Tournee tournee) {
    }

    /** One past or planned use of a resource, with its tournée (RL03 "suivre"). */
    public record Utilisation(Affectation affectation, Tournee tournee) {
    }

    /** RL11: the resource after the change, and the planned tournées it can no longer serve. */
    public record ChangementDisponibilite(Ressource ressource, List<Utilisation> tourneesImpactees) {
    }

    /**
     * RL08/RL09/RL10 "Affecter ...". The affectation takes the tournée's date.
     * Refused when the tournée is finished or cancelled, when the resource is
     * out of service, or when it already works on that day.
     */
    @Transactional
    public Affectation affecter(String tourneeId, String ressourceId, LocalDate dateIgnoree, Double quantite) {
        Tournee tournee = tourneeAffectable(tourneeId);
        return affecter(tournee, ressourceService.trouver(ressourceId), quantite);
    }

    /** RL08-RL10 from the calendar: several resources at once, all or nothing. */
    @Transactional
    public List<Affectation> affecterPlusieurs(String tourneeId, List<String> ressourceIds) {
        if (ressourceIds == null || ressourceIds.isEmpty()) {
            throw new RequeteInvalideException("Sélectionnez au moins une ressource.");
        }
        Tournee tournee = tourneeAffectable(tourneeId);
        List<Affectation> creees = new ArrayList<>();
        for (String ressourceId : new LinkedHashSet<>(ressourceIds)) {
            creees.add(affecter(tournee, ressourceService.trouver(ressourceId), null));
        }
        return creees;
    }

    private Affectation affecter(Tournee tournee, Ressource ressource, Double quantite) {
        String nom = libelle(ressource);
        if (RessourceService.estHorsService(ressource)) {
            String etat = ressource instanceof Ouvrier ? "indisponible" : "en maintenance";
            throw new ConflitMetierException(nom + " n'est pas disponible : " + etat
                    + (ressource.getMotifIndisponibilite() != null ? " (" + ressource.getMotifIndisponibilite() + ")" : "") + ".");
        }
        LocalDate jour = tournee.getDatePrevue();
        for (Affectation existante : affectationRepository.findByRessourceIdAndStatutAffectationIn(ressource.getId(), ACTIVES)) {
            if (existante.getTourneeId().equals(tournee.getId())) {
                throw new ConflitMetierException(nom + " n'est pas disponible : déjà affecté(e) à cette tournée.");
            }
            if (jour.equals(existante.getDateAffectation())) {
                throw new ConflitMetierException(nom + " n'est pas disponible le " + jour
                        + " : déjà affecté(e) à une autre tournée ce jour-là.");
            }
        }

        Affectation affectation = new Affectation();
        affectation.setTourneeId(tournee.getId());
        affectation.setRessourceId(ressource.getId());
        affectation.setDateAffectation(jour);
        affectation.setQuantite(quantite != null ? quantite : 1.0);
        affectation.setStatutAffectation(tournee.getStatutTournee() == StatutTournee.EN_COURS
                ? StatutAffectation.EN_COURS : StatutAffectation.PLANIFIEE);
        Affectation sauvegardee = affectationRepository.save(affectation);
        ressourceService.actualiserStatut(ressource, true);
        log.info("Ressource {} affectée à la tournée {} ({})", ressource.getId(), tournee.getId(), jour);
        return sauvegardee;
    }

    /**
     * Takes a resource off a tournée. Before the tournée is over this cancels
     * the affectation (ANNULEE: it never worked there); on a finished tournée
     * it simply ends it. Already ended affectations are returned unchanged.
     */
    @Transactional
    public Affectation liberer(String idAffectation) {
        Affectation affectation = affectationRepository.findById(idAffectation)
                .orElseThrow(() -> new RessourceIntrouvableException("Affectation introuvable: " + idAffectation));
        if (!ACTIVES.contains(affectation.getStatutAffectation())) {
            return affectation;
        }
        boolean tourneeFinie = tourneeRepository.findById(affectation.getTourneeId())
                .map(t -> t.getStatutTournee() == StatutTournee.TERMINEE).orElse(true);
        affectation.setStatutAffectation(tourneeFinie || affectation.getStatutAffectation() == StatutAffectation.EN_COURS
                ? StatutAffectation.TERMINEE : StatutAffectation.ANNULEE);
        Affectation sauvegardee = affectationRepository.save(affectation);
        recalculerStatut(affectation.getRessourceId());
        log.info("Affectation {} libérée ({})", idAffectation, sauvegardee.getStatutAffectation());
        return sauvegardee;
    }

    /** CE05: the tournée started, its resources are at work. */
    @Transactional
    public void demarrerPourTournee(String tourneeId) {
        for (Affectation affectation : affectationRepository.findByTourneeId(tourneeId)) {
            if (affectation.getStatutAffectation() == StatutAffectation.PLANIFIEE) {
                affectation.setStatutAffectation(StatutAffectation.EN_COURS);
                affectationRepository.save(affectation);
            }
        }
    }

    /**
     * CE10: the tournée is closed, its resources are free again. Before this,
     * they stayed RESERVEE until the logistique freed each one by hand.
     */
    @Transactional
    public int terminerPourTournee(String tourneeId) {
        return finirPourTournee(tourneeId, StatutAffectation.TERMINEE);
    }

    /** RC15: a cancelled tournée gives its resources back. Returns how many were cancelled. */
    @Transactional
    public int annulerPourTournee(String tourneeId) {
        int annulees = finirPourTournee(tourneeId, StatutAffectation.ANNULEE);
        log.info("Tournée {} annulée: {} affectation(s) annulée(s), ressources libérées", tourneeId, annulees);
        return annulees;
    }

    private int finirPourTournee(String tourneeId, StatutAffectation statutFinal) {
        int n = 0;
        for (Affectation affectation : affectationRepository.findByTourneeId(tourneeId)) {
            if (ACTIVES.contains(affectation.getStatutAffectation())) {
                affectation.setStatutAffectation(statutFinal);
                affectationRepository.save(affectation);
                recalculerStatut(affectation.getRessourceId());
                n++;
            }
        }
        return n;
    }

    /**
     * RL11 "Mettre à jour les disponibilités": an ouvrier off work or back,
     * matériel in maintenance / broken down or back. Planned affectations are
     * kept -- the logistique decides how to replace the resource -- but the
     * responsables collecte and the chefs d'équipe of those tournées are told.
     */
    @Transactional
    public ChangementDisponibilite changerDisponibilite(String ressourceId, boolean disponible, String motif) {
        Ressource ressource = ressourceService.trouver(ressourceId);
        String raison = motif == null || motif.isBlank() ? null : motif.strip();
        ressourceService.changerEtatService(ressource, disponible, raison);
        Ressource sauvegardee = ressourceService.actualiserStatut(ressource, estEngagee(ressourceId));

        List<Utilisation> impactees = List.of();
        if (!disponible) {
            impactees = utilisationsAVenir(ressourceId);
            if (!impactees.isEmpty()) {
                prevenirDesTourneesImpactees(sauvegardee, raison, impactees);
            }
        }
        log.info("Ressource {} {} ({} tournée(s) impactée(s))", ressourceId, disponible ? "remise en service" : "hors service",
                impactees.size());
        return new ChangementDisponibilite(sauvegardee, impactees);
    }

    /** RL07 "Consulter la disponibilité des ressources" on a given day, for every resource. */
    public List<DisponibiliteJour> disponibilitesAu(LocalDate date) {
        Map<String, Affectation> occupees = affectationRepository.findByDateAffectationAndStatutAffectationIn(date, ACTIVES)
                .stream().collect(Collectors.toMap(Affectation::getRessourceId, Function.identity(), (a, b) -> a));
        Map<String, Tournee> tournees = tourneeRepository.findAllById(
                        occupees.values().stream().map(Affectation::getTourneeId).collect(Collectors.toSet())).stream()
                .collect(Collectors.toMap(Tournee::getId, Function.identity()));
        return ressourceService.listerToutes().stream().map(r -> {
            if (RessourceService.estHorsService(r)) {
                String etat = r instanceof Ouvrier ? "Indisponible" : "En maintenance";
                return new DisponibiliteJour(r, false,
                        etat + (r.getMotifIndisponibilite() != null ? " : " + r.getMotifIndisponibilite() : ""), null, null);
            }
            Affectation a = occupees.get(r.getId());
            if (a != null) {
                Tournee t = tournees.get(a.getTourneeId());
                return new DisponibiliteJour(r, false, "Affecté(e) à la tournée du " + date, a, t);
            }
            return new DisponibiliteJour(r, true, null, null, null);
        }).toList();
    }

    /** RL03 "suivre": every affectation of a resource with its tournée, most recent first. */
    public List<Utilisation> historique(String ressourceId) {
        ressourceService.trouver(ressourceId);
        return avecTournees(affectationRepository.findByRessourceId(ressourceId)).stream()
                .sorted(Comparator.comparing((Utilisation u) -> u.affectation().getDateAffectation(),
                        Comparator.nullsLast(Comparator.reverseOrder())))
                .toList();
    }

    /** CE03/RC10: resources assigned to a given tournee. */
    public List<Affectation> listerPourTournee(String tourneeId) {
        return affectationRepository.findByTourneeId(tourneeId);
    }

    public List<Affectation> listerPourRessource(String ressourceId) {
        return affectationRepository.findByRessourceId(ressourceId);
    }

    private Tournee tourneeAffectable(String tourneeId) {
        Tournee tournee = tourneeRepository.findById(tourneeId)
                .orElseThrow(() -> new RessourceIntrouvableException("Tournée introuvable: " + tourneeId));
        if (tournee.getStatutTournee() != StatutTournee.PLANIFIEE && tournee.getStatutTournee() != StatutTournee.EN_COURS) {
            throw new ConflitMetierException("Cette tournée est terminée ou annulée : on ne peut plus lui affecter de ressources.");
        }
        return tournee;
    }

    private boolean estEngagee(String ressourceId) {
        return !affectationRepository.findByRessourceIdAndStatutAffectationIn(ressourceId, ACTIVES).isEmpty();
    }

    private void recalculerStatut(String ressourceId) {
        Ressource ressource = ressourceService.trouver(ressourceId);
        ressourceService.actualiserStatut(ressource, estEngagee(ressourceId));
    }

    private List<Utilisation> utilisationsAVenir(String ressourceId) {
        LocalDate aujourdhui = LocalDate.now();
        return avecTournees(affectationRepository.findByRessourceIdAndStatutAffectationIn(ressourceId, ACTIVES)).stream()
                .filter(u -> u.affectation().getDateAffectation() == null || !u.affectation().getDateAffectation().isBefore(aujourdhui))
                .sorted(Comparator.comparing(u -> u.affectation().getDateAffectation(), Comparator.nullsLast(Comparator.naturalOrder())))
                .toList();
    }

    private List<Utilisation> avecTournees(List<Affectation> affectations) {
        Map<String, Tournee> tournees = tourneeRepository.findAllById(
                        affectations.stream().map(Affectation::getTourneeId).collect(Collectors.toSet())).stream()
                .collect(Collectors.toMap(Tournee::getId, Function.identity()));
        return affectations.stream().map(a -> new Utilisation(a, tournees.get(a.getTourneeId()))).toList();
    }

    private void prevenirDesTourneesImpactees(Ressource ressource, String motif, List<Utilisation> impactees) {
        String dates = impactees.stream().map(u -> String.valueOf(u.affectation().getDateAffectation()))
                .distinct().collect(Collectors.joining(", "));
        String message = libelle(ressource) + " n'est plus disponible" + (motif != null ? " (" + motif + ")" : "")
                + ". Cette ressource était prévue pour la ou les tournées du " + dates + " : la logistique va la remplacer.";
        utilisateurRepository.findActifsParClasse(ResponsableCollecte.class.getName())
                .forEach(rc -> notificationService.envoyer(rc.getId(), "Ressource indisponible", message, null));
        impactees.stream().map(Utilisation::tournee).filter(t -> t != null && t.getChefEquipeId() != null)
                .map(Tournee::getChefEquipeId).distinct()
                .forEach(chef -> notificationService.envoyer(chef, "Ressource indisponible", message, null));
    }

    /** "Benne BN-001", "Ouvrier Ali Ben Salah": for messages. */
    static String libelle(Ressource r) {
        if (r instanceof Ouvrier o) {
            String nom = ((o.getPrenom() != null ? o.getPrenom() : "") + " " + (o.getNom() != null ? o.getNom() : "")).trim();
            return "L'ouvrier " + (nom.isEmpty() ? r.getReference() : nom);
        }
        String type = r instanceof Benne ? "La benne " : r instanceof Tracteur ? "Le tracteur " : "L'équipement ";
        return type + r.getReference();
    }
}
