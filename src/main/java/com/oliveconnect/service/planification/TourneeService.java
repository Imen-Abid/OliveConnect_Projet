package com.oliveconnect.service.planification;

import com.oliveconnect.entity.enums.StatutDemande;
import com.oliveconnect.entity.enums.StatutTournee;
import com.oliveconnect.entity.enums.StatutVerger;
import com.oliveconnect.entity.planification.Tournee;
import com.oliveconnect.entity.vergers.DemandeRecolte;
import com.oliveconnect.exception.AccesRefuseException;
import com.oliveconnect.exception.ConflitMetierException;
import com.oliveconnect.exception.RessourceIntrouvableException;
import com.oliveconnect.repository.planification.TourneeRepository;
import com.oliveconnect.repository.vergers.DemandeRecolteRepository;
import com.oliveconnect.service.vergers.NotificationService;
import com.oliveconnect.service.vergers.VergerService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Cross-domain dependencies, and a refinement of the rule from step 13.
 * There I said "prefer repository-to-repository over service-to-service, to
 * avoid tangling the dependency graph" -- true for a plain lookup or a
 * field update, which is why this still injects vergers'
 * DemandeRecolteRepository directly (just reading a few fields and setting
 * tourneeId, no DemandeRecolteService behaviour needed).
 *
 * But this also injects VergerService and NotificationService, not their
 * repositories -- because here we DO want their actual behaviour:
 * VergerService.changerStatut and NotificationService.envoyer already
 * encapsulate "find or fail" + the operation itself, and re-implementing
 * that here would duplicate logic instead of reusing it. The real rule
 * isn't "repository good, service bad" -- it's "reuse behaviour you'd
 * otherwise duplicate; go straight to the repository for a plain lookup."
 */
@Slf4j
@Service
public class TourneeService {

    private final TourneeRepository tourneeRepository;
    private final DemandeRecolteRepository demandeRecolteRepository;
    private final VergerService vergerService;
    private final NotificationService notificationService;

    public TourneeService(TourneeRepository tourneeRepository, DemandeRecolteRepository demandeRecolteRepository,
                           VergerService vergerService, NotificationService notificationService) {
        this.tourneeRepository = tourneeRepository;
        this.demandeRecolteRepository = demandeRecolteRepository;
        this.vergerService = vergerService;
        this.notificationService = notificationService;
    }

    /**
     * RC09/RC10 "Planifier les collectes" + "Constituer les tournées".
     * Transactional: besides creating the Tournee, every grouped
     * DemandeRecolte gets its tourneeId set -- partial completion would
     * leave demandes "in" a tournee that doesn't list them back, or vice
     * versa. Note: the notification sends below ride along inside this same
     * transaction as a side effect of being nested calls (Spring's default
     * propagation), not because a missed notification needs that
     * protection -- same stance as step 13, just worth being precise that
     * it's incidental here, not a second deliberate reason.
     */
    @Transactional
    public Tournee planifierTournee(String chefEquipeId, LocalDate datePrevue, List<String> demandeIds) {
        // findAllById (one $in query) instead of findById in a loop (N round-trips) --
        // fixed after a review flagged this as an N+1 pattern across three call sites.
        List<DemandeRecolte> demandes = demandeRecolteRepository.findAllById(demandeIds);
        if (demandes.size() != demandeIds.size()) {
            Set<String> trouvees = demandes.stream().map(DemandeRecolte::getId).collect(Collectors.toSet());
            List<String> manquantes = demandeIds.stream().filter(id -> !trouvees.contains(id)).toList();
            throw new RessourceIntrouvableException("Demandes introuvables: " + manquantes);
        }

        double quantiteTotale = 0;
        for (DemandeRecolte demande : demandes) {
            if (demande.getStatutRecolte() != StatutDemande.VALIDEE) {
                throw new ConflitMetierException("Seules les demandes VALIDEE peuvent être groupées dans une tournée: " + demande.getId());
            }
            quantiteTotale += demande.getQuantiteEstimee() != null ? demande.getQuantiteEstimee() : 0;
        }

        Tournee tournee = new Tournee();
        tournee.setChefEquipeId(chefEquipeId);
        tournee.setDatePrevue(datePrevue);
        tournee.setStatutTournee(StatutTournee.PLANIFIEE);
        tournee.setQuantiteTotale(quantiteTotale);
        tournee.setDemandeIds(new ArrayList<>(demandeIds));
        Tournee sauvegardee = tourneeRepository.save(tournee);

        for (DemandeRecolte demande : demandes) {
            demande.setTourneeId(sauvegardee.getId());
            demandeRecolteRepository.save(demande);
            notificationService.envoyer(demande.getAgriculteurId(), "Tournée planifiée",
                    "Une tournée a été planifiée le " + datePrevue + " pour votre demande de récolte.", null);
        }

        return sauvegardee;
    }

    /** CE02 "Consulter les tournées affectées". */
    public List<Tournee> listerTourneesAffectees(String chefEquipeId) {
        return tourneeRepository.findByChefEquipeId(chefEquipeId);
    }

    public List<Tournee> listerParStatut(StatutTournee statut) {
        return tourneeRepository.findByStatutTournee(statut);
    }

    /** CE03 "Consulter les détails d'une tournée". */
    public Tournee consulterDetails(String id) {
        return trouverOuEchouer(id);
    }

    /** CE05 "Démarrer une tournée"; also moves every grouped verger to EN_COURS_RECOLTE (CE08). */
    public Tournee demarrerTournee(String id, String chefEquipeId) {
        Tournee tournee = trouverOuEchouer(id);
        exigerChefEquipe(tournee, chefEquipeId);
        if (tournee.getStatutTournee() != StatutTournee.PLANIFIEE) {
            throw new ConflitMetierException("Cette tournée a déjà démarré ou est terminée.");
        }
        tournee.setStatutTournee(StatutTournee.EN_COURS);
        Tournee sauvegardee = tourneeRepository.save(tournee);
        changerStatutVergersGroupes(tournee, StatutVerger.EN_COURS_RECOLTE);
        log.info("Tournée {} démarrée par le chef d'équipe {}", id, chefEquipeId);
        return sauvegardee;
    }

    /**
     * CE07 "Enregistrer les quantités récoltées". Overwrites quantiteTotale
     * with the actual collected amount -- the diagram gives Tournee a single
     * quantiteTotale field, no separate "estimée" vs "réelle", so this
     * field's meaning shifts from estimate to actual across the tournee's
     * lifecycle rather than there being a second field for it.
     */
    public Tournee enregistrerQuantiteRecoltee(String id, String chefEquipeId, Double quantiteReelle) {
        Tournee tournee = trouverOuEchouer(id);
        exigerChefEquipe(tournee, chefEquipeId);
        if (tournee.getStatutTournee() != StatutTournee.EN_COURS) {
            throw new ConflitMetierException("La tournée doit être EN_COURS pour enregistrer une quantité récoltée.");
        }
        tournee.setQuantiteTotale(quantiteReelle);
        return tourneeRepository.save(tournee);
    }

    /** CE10 "Clôturer une tournée"; also moves every grouped verger to RECOLTE_TERMINEE (CE08). */
    public Tournee cloturerTournee(String id, String chefEquipeId) {
        Tournee tournee = trouverOuEchouer(id);
        exigerChefEquipe(tournee, chefEquipeId);
        if (tournee.getStatutTournee() != StatutTournee.EN_COURS) {
            throw new ConflitMetierException("Seule une tournée EN_COURS peut être clôturée.");
        }
        tournee.setStatutTournee(StatutTournee.TERMINEE);
        Tournee sauvegardee = tourneeRepository.save(tournee);
        changerStatutVergersGroupes(tournee, StatutVerger.RECOLTE_TERMINEE);
        log.info("Tournée {} clôturée par le chef d'équipe {}", id, chefEquipeId);
        return sauvegardee;
    }

    private void changerStatutVergersGroupes(Tournee tournee, StatutVerger statut) {
        List<DemandeRecolte> demandes = demandeRecolteRepository.findAllById(tournee.getDemandeIds());
        Set<String> vergerIds = demandes.stream()
                .map(DemandeRecolte::getVergerId)
                .collect(Collectors.toCollection(LinkedHashSet::new));
        vergerIds.forEach(vergerId -> vergerService.changerStatut(vergerId, statut));
    }

    private Tournee trouverOuEchouer(String id) {
        return tourneeRepository.findById(id)
                .orElseThrow(() -> new RessourceIntrouvableException("Tournée introuvable: " + id));
    }

    private void exigerChefEquipe(Tournee tournee, String chefEquipeId) {
        if (!tournee.getChefEquipeId().equals(chefEquipeId)) {
            throw new AccesRefuseException("Cette tournée n'est pas dirigée par ce chef d'équipe.");
        }
    }
}
