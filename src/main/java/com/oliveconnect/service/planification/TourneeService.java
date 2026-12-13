package com.oliveconnect.service.planification;

import com.oliveconnect.entity.enums.StatutCollecte;
import com.oliveconnect.entity.enums.StatutDemande;
import com.oliveconnect.entity.enums.StatutPressoir;
import com.oliveconnect.entity.enums.StatutTournee;
import com.oliveconnect.entity.pressoirs.Pressoir;
import com.oliveconnect.repository.pressoirs.PressoirRepository;
import com.oliveconnect.service.pressoirs.CapacitePressoirService;
import com.oliveconnect.entity.enums.StatutVerger;
import com.oliveconnect.entity.planification.SuiviCollecte;
import com.oliveconnect.entity.planification.Tournee;
import com.oliveconnect.entity.utilisateurs.ChefEquipe;
import com.oliveconnect.entity.utilisateurs.ResponsableLogistique;
import com.oliveconnect.entity.utilisateurs.Utilisateur;
import com.oliveconnect.entity.vergers.DemandeRecolte;
import com.oliveconnect.exception.AccesRefuseException;
import com.oliveconnect.exception.ConflitMetierException;
import com.oliveconnect.exception.RequeteInvalideException;
import com.oliveconnect.exception.RessourceIntrouvableException;
import com.oliveconnect.repository.planification.TourneeRepository;
import com.oliveconnect.repository.utilisateurs.UtilisateurRepository;
import com.oliveconnect.repository.vergers.DemandeRecolteRepository;
import com.oliveconnect.service.vergers.NotificationService;
import com.oliveconnect.service.vergers.VergerService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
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
 * But this also injects VergerService, NotificationService and
 * AffectationService, not their repositories -- because here we DO want
 * their actual behaviour (find-or-fail + the operation itself, or releasing
 * resources), and re-implementing that here would duplicate logic. The real
 * rule isn't "repository good, service bad" -- it's "reuse behaviour you'd
 * otherwise duplicate; go straight to the repository for a plain lookup."
 */
@Slf4j
@Service
public class TourneeService {

    private final TourneeRepository tourneeRepository;
    private final DemandeRecolteRepository demandeRecolteRepository;
    private final VergerService vergerService;
    private final NotificationService notificationService;
    private final UtilisateurRepository utilisateurRepository;
    private final AffectationService affectationService;
    private final PressoirRepository pressoirRepository;
    private final CapacitePressoirService capacitePressoirService;

    public TourneeService(TourneeRepository tourneeRepository, DemandeRecolteRepository demandeRecolteRepository,
                           VergerService vergerService, NotificationService notificationService,
                           UtilisateurRepository utilisateurRepository, AffectationService affectationService,
                           PressoirRepository pressoirRepository, CapacitePressoirService capacitePressoirService) {
        this.pressoirRepository = pressoirRepository;
        this.capacitePressoirService = capacitePressoirService;
        this.tourneeRepository = tourneeRepository;
        this.demandeRecolteRepository = demandeRecolteRepository;
        this.vergerService = vergerService;
        this.notificationService = notificationService;
        this.utilisateurRepository = utilisateurRepository;
        this.affectationService = affectationService;
    }

    /**
     * RC09/RC10 "Planifier les collectes" + "Constituer les tournées".
     * Transactional: besides creating the Tournee, every grouped
     * DemandeRecolte gets its tourneeId set -- partial completion would
     * leave demandes "in" a tournee that doesn't list them back, or vice
     * versa. The chef d'équipe and the logistique are told (RC12: the
     * logistique affects the resources once a tournée exists).
     */
    @Transactional
    public Tournee planifierTournee(String chefEquipeId, LocalDate datePrevue, List<String> demandeIds) {
        return planifierTournee(chefEquipeId, datePrevue, demandeIds, null);
    }

    /** pressoirId (RP02): where the olives are delivered; null keeps the old behaviour (no destination). */
    @Transactional
    public Tournee planifierTournee(String chefEquipeId, LocalDate datePrevue, List<String> demandeIds, String pressoirId) {
        exigerDateNonPassee(datePrevue);
        Utilisateur chef = exigerChefEquipeActif(chefEquipeId);
        List<DemandeRecolte> demandes = chargerDemandesPlanifiables(demandeIds, null);
        Pressoir pressoir = pressoirId == null || pressoirId.isBlank() ? null : exigerPressoirOuvert(pressoirId);

        Tournee tournee = new Tournee();
        tournee.setChefEquipeId(chefEquipeId);
        tournee.setDatePrevue(datePrevue);
        tournee.setStatutTournee(StatutTournee.PLANIFIEE);
        double quantite = sommeEstimee(demandes);
        tournee.setQuantiteTotale(quantite);
        tournee.setQuantiteEstimee(quantite);
        tournee.setDemandeIds(new ArrayList<>(new LinkedHashSet<>(demandeIds)));
        tournee.setPressoirId(pressoir != null ? pressoir.getId() : null);
        double disponibleAvant = pressoir != null ? capacitePressoirService.capaciteAu(pressoir, datePrevue).disponible() : 0;
        Tournee sauvegardee = tourneeRepository.save(tournee);
        if (pressoir != null) {
            notifierPressoir(pressoir, "Livraison prévue", "Une tournée livrera votre pressoir le " + datePrevue + " : "
                    + demandes.size() + " verger(s), " + Math.round(quantite) + " kg estimés." + depassement(quantite, disponibleAvant));
        }

        for (DemandeRecolte demande : demandes) {
            demande.setTourneeId(sauvegardee.getId());
            demandeRecolteRepository.save(demande);
            notificationService.envoyer(demande.getAgriculteurId(), "Tournée planifiée",
                    "Une tournée a été planifiée le " + datePrevue + " pour votre demande de récolte.", null);
        }
        notificationService.envoyer(chef.getId(), "Nouvelle tournée",
                "Une tournée vous est confiée le " + datePrevue + " (" + demandes.size() + " collecte(s), "
                        + Math.round(quantite) + " kg estimés).", null);
        notifierLogistique("Tournée à équiper",
                "Nouvelle tournée le " + datePrevue + " : " + demandes.size() + " collecte(s), "
                        + Math.round(quantite) + " kg estimés. Merci d'y affecter les ressources nécessaires.");
        return sauvegardee;
    }

    /**
     * RC09 "Planifier les collectes" (change the date) + RC15 "Gérer les urgences"
     * (reorganise: add an urgent demande, move one to another tournée, hand the
     * tournée to another chef). Only while PLANIFIEE: once started, the chef
     * d'équipe is on the ground with the current plan.
     */
    @Transactional
    public Tournee modifierTournee(String id, String chefEquipeId, LocalDate datePrevue, List<String> demandeIds) {
        return modifierTournee(id, chefEquipeId, datePrevue, demandeIds, null);
    }

    /** pressoirId null keeps the current destination. */
    @Transactional
    public Tournee modifierTournee(String id, String chefEquipeId, LocalDate datePrevue, List<String> demandeIds, String pressoirId) {
        Tournee tournee = trouverOuEchouer(id);
        if (tournee.getStatutTournee() != StatutTournee.PLANIFIEE) {
            throw new ConflitMetierException("Seule une tournée PLANIFIEE peut être modifiée (statut actuel : "
                    + tournee.getStatutTournee() + ").");
        }
        if (demandeIds == null || demandeIds.isEmpty()) {
            throw new RequeteInvalideException("Une tournée doit contenir au moins une demande. Pour la supprimer, annulez-la.");
        }
        exigerDateNonPassee(datePrevue);
        Utilisateur chef = exigerChefEquipeActif(chefEquipeId);
        List<DemandeRecolte> nouvelles = chargerDemandesPlanifiables(demandeIds, id);
        String ancienPressoirId = tournee.getPressoirId();
        String nouveauPressoirId = pressoirId == null || pressoirId.isBlank() ? ancienPressoirId : pressoirId;
        Pressoir nouveauPressoir = nouveauPressoirId == null ? null
                : nouveauPressoirId.equals(ancienPressoirId) ? pressoirRepository.findById(nouveauPressoirId).orElse(null)
                : exigerPressoirOuvert(nouveauPressoirId);

        Set<String> avant = new HashSet<>(tournee.getDemandeIds());
        Set<String> apres = new LinkedHashSet<>(demandeIds);
        LocalDate ancienneDate = tournee.getDatePrevue();
        String ancienChef = tournee.getChefEquipeId();

        // Removed demandes go back to "à planifier".
        List<String> retirees = avant.stream().filter(d -> !apres.contains(d)).toList();
        for (DemandeRecolte demande : demandeRecolteRepository.findAllById(retirees)) {
            demande.setTourneeId(null);
            demandeRecolteRepository.save(demande);
            notificationService.envoyer(demande.getAgriculteurId(), "Collecte replanifiée",
                    "Votre demande de récolte a été retirée de la tournée du " + ancienneDate
                            + " ; elle sera replanifiée prochainement.", null);
        }
        for (DemandeRecolte demande : nouvelles) {
            boolean ajoutee = !avant.contains(demande.getId());
            if (ajoutee) {
                demande.setTourneeId(id);
                demandeRecolteRepository.save(demande);
                notificationService.envoyer(demande.getAgriculteurId(), "Tournée planifiée",
                        "Une tournée a été planifiée le " + datePrevue + " pour votre demande de récolte.", null);
            } else if (!datePrevue.equals(ancienneDate)) {
                notificationService.envoyer(demande.getAgriculteurId(), "Date de collecte modifiée",
                        "La collecte de votre récolte est déplacée du " + ancienneDate + " au " + datePrevue + ".", null);
            }
        }

        tournee.setChefEquipeId(chefEquipeId);
        tournee.setDatePrevue(datePrevue);
        tournee.setDemandeIds(new ArrayList<>(apres));
        double quantite = sommeEstimee(nouvelles);
        tournee.setQuantiteTotale(quantite);
        tournee.setQuantiteEstimee(quantite);
        tournee.setPressoirId(nouveauPressoirId);
        Tournee sauvegardee = tourneeRepository.save(tournee);

        if (ancienPressoirId != null && !ancienPressoirId.equals(nouveauPressoirId)) {
            pressoirRepository.findById(ancienPressoirId).ifPresent(p -> notifierPressoir(p, "Livraison annulée",
                    "La tournée du " + ancienneDate + " est réorientée vers un autre pressoir."));
        }
        if (nouveauPressoir != null) {
            boolean nouveau = !nouveauPressoir.getId().equals(ancienPressoirId);
            double disponible = capacitePressoirService.capaciteAu(nouveauPressoir, datePrevue).disponible();
            notifierPressoir(nouveauPressoir, nouveau ? "Livraison prévue" : "Livraison modifiée",
                    (nouveau ? "Une tournée livrera votre pressoir le " : "La livraison prévue le " + ancienneDate + " arrive désormais le ")
                            + datePrevue + " : " + nouvelles.size() + " verger(s), " + Math.round(quantite) + " kg estimés."
                            + (disponible < 0.5 ? " Attention : la capacité de ce jour est atteinte." : ""));
        }

        String resume = "tournée du " + datePrevue + " : " + nouvelles.size() + " collecte(s), " + Math.round(quantite) + " kg estimés";
        if (!chefEquipeId.equals(ancienChef)) {
            notificationService.envoyer(ancienChef, "Tournée retirée",
                    "La tournée du " + ancienneDate + " a été confiée à un autre chef d'équipe.", null);
            notificationService.envoyer(chef.getId(), "Nouvelle tournée", "Une tournée vous est confiée : " + resume + ".", null);
        } else {
            notificationService.envoyer(chef.getId(), "Tournée modifiée", "Votre " + resume + ".", null);
        }
        notifierLogistique("Tournée modifiée", "La " + resume + " a été réorganisée. Vérifiez que les ressources affectées conviennent.");
        log.info("Tournée {} modifiée: date {} -> {}, chef {} -> {}, demandes {} -> {}", id, ancienneDate, datePrevue,
                ancienChef, chefEquipeId, avant.size(), apres.size());
        return sauvegardee;
    }

    /**
     * RC15 "Gérer les urgences": cancel a PLANIFIEE tournée. Its demandes go back to
     * "à planifier" (still VALIDEE), its resources are released, everyone involved is told.
     */
    @Transactional
    public Tournee annulerTournee(String id, String motif) {
        Tournee tournee = trouverOuEchouer(id);
        if (tournee.getStatutTournee() != StatutTournee.PLANIFIEE) {
            throw new ConflitMetierException("Seule une tournée PLANIFIEE peut être annulée (statut actuel : "
                    + tournee.getStatutTournee() + ").");
        }
        String raison = motif == null || motif.isBlank() ? "" : " Motif : " + motif.trim();

        for (DemandeRecolte demande : demandeRecolteRepository.findAllById(tournee.getDemandeIds())) {
            demande.setTourneeId(null);
            demandeRecolteRepository.save(demande);
            notificationService.envoyer(demande.getAgriculteurId(), "Collecte replanifiée",
                    "La tournée du " + tournee.getDatePrevue() + " prévue pour votre récolte est annulée ;"
                            + " votre demande sera replanifiée prochainement." + raison, null);
        }
        int ressourcesLiberees = affectationService.annulerPourTournee(id);

        tournee.setStatutTournee(StatutTournee.ANNULEE);
        Tournee sauvegardee = tourneeRepository.save(tournee);
        if (tournee.getPressoirId() != null) {
            pressoirRepository.findById(tournee.getPressoirId()).ifPresent(p -> notifierPressoir(p, "Livraison annulée",
                    "La tournée du " + tournee.getDatePrevue() + " qui devait livrer votre pressoir est annulée."));
        }
        notificationService.envoyer(tournee.getChefEquipeId(), "Tournée annulée",
                "La tournée du " + tournee.getDatePrevue() + " est annulée." + raison, null);
        notifierLogistique("Tournée annulée", "La tournée du " + tournee.getDatePrevue() + " est annulée : "
                + ressourcesLiberees + " ressource(s) libérée(s)." + raison);
        log.info("Tournée {} annulée ({} ressource(s) libérée(s))", id, ressourcesLiberees);
        return sauvegardee;
    }

    /**
     * RC12 "Affecter les ressources" -- "coordonner l'affectation avec le responsable
     * logistique": the RC can't affect resources directly (that's the logistique's job,
     * AffectationController), but can ask for them. Returns how many were notified.
     */
    public int demanderRessources(String id, String message) {
        Tournee tournee = trouverOuEchouer(id);
        if (tournee.getStatutTournee() != StatutTournee.PLANIFIEE && tournee.getStatutTournee() != StatutTournee.EN_COURS) {
            throw new ConflitMetierException("Des ressources ne peuvent être demandées que pour une tournée PLANIFIEE ou EN_COURS.");
        }
        if (message == null || message.isBlank()) {
            throw new RequeteInvalideException("Précisez les ressources demandées.");
        }
        int notifies = notifierLogistique("Demande de ressources",
                "Tournée du " + tournee.getDatePrevue() + " (" + tournee.getStatutTournee() + ") : " + message.trim());
        if (notifies == 0) {
            throw new ConflitMetierException("Aucun responsable logistique actif à prévenir.");
        }
        return notifies;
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

    /** RC13: the demandes grouped in a tournée, in the tournée's order. */
    public List<DemandeRecolte> demandesDeLaTournee(String id) {
        Tournee tournee = trouverOuEchouer(id);
        List<DemandeRecolte> demandes = demandeRecolteRepository.findAllById(tournee.getDemandeIds());
        List<String> ordre = tournee.getDemandeIds();
        return demandes.stream().sorted((a, b) -> Integer.compare(ordre.indexOf(a.getId()), ordre.indexOf(b.getId()))).toList();
    }

    /** RC10: who a tournée can be given to -- active chefs d'équipe. */
    public List<Utilisateur> listerChefsEquipeActifs() {
        return utilisateurRepository.findActifsParClasse(ChefEquipe.class.getName());
    }

    /**
     * CE05 "Démarrer une tournée". Creates the verger-by-verger progress entries
     * (CE06); each verger moves to EN_COURS_RECOLTE when the chef starts working
     * on it (SuiviTourneeService.commencer), no longer all at once here.
     */
    public Tournee demarrerTournee(String id, String chefEquipeId) {
        Tournee tournee = trouverOuEchouer(id);
        exigerChefEquipe(tournee, chefEquipeId);
        if (tournee.getStatutTournee() != StatutTournee.PLANIFIEE) {
            throw new ConflitMetierException("Cette tournée a déjà démarré, est terminée ou annulée.");
        }
        tournee.setStatutTournee(StatutTournee.EN_COURS);
        tournee.setDateDemarrage(LocalDateTime.now());
        tournee.synchroniserSuivis();
        tournee.noter("Tournée démarrée (" + tournee.getDemandeIds().size() + " verger(s) à collecter).", true);
        Tournee sauvegardee = tourneeRepository.save(tournee);
        affectationService.demarrerPourTournee(id);
        log.info("Tournée {} démarrée par le chef d'équipe {}", id, chefEquipeId);
        return sauvegardee;
    }

    /**
     * CE07 "Enregistrer les quantités récoltées". Overwrites quantiteTotale
     * with the actual collected amount; the planned amount stays in
     * quantiteEstimee (RC14 compares them).
     */
    public Tournee enregistrerQuantiteRecoltee(String id, String chefEquipeId, Double quantiteReelle) {
        Tournee tournee = trouverOuEchouer(id);
        exigerChefEquipe(tournee, chefEquipeId);
        if (tournee.getStatutTournee() != StatutTournee.EN_COURS) {
            throw new ConflitMetierException("La tournée doit être EN_COURS pour enregistrer une quantité récoltée.");
        }
        if (tournee.getQuantiteEstimee() == null) {
            tournee.setQuantiteEstimee(tournee.getQuantiteTotale());
        }
        tournee.setQuantiteTotale(quantiteReelle);
        tournee.noter("Quantité totale saisie : " + formaterKg(quantiteReelle) + ".", true);
        return tourneeRepository.save(tournee);
    }

    /**
     * CE10 "Clôturer une tournée". Closing means "everything not declared
     * NON_REALISEE was collected": collectes still A_FAIRE or EN_COURS become
     * TERMINEE (without a per-verger quantity), and the vergers of every
     * collected demande move to RECOLTE_TERMINEE (CE08). The screen warns the
     * chef before closing with collectes left.
     */
    public Tournee cloturerTournee(String id, String chefEquipeId) {
        Tournee tournee = trouverOuEchouer(id);
        exigerChefEquipe(tournee, chefEquipeId);
        if (tournee.getStatutTournee() != StatutTournee.EN_COURS) {
            throw new ConflitMetierException("Seule une tournée EN_COURS peut être clôturée.");
        }
        LocalDateTime maintenant = LocalDateTime.now();
        List<String> collectees = new ArrayList<>();
        for (SuiviCollecte suivi : tournee.synchroniserSuivis()) {
            if (suivi.getStatut() == StatutCollecte.A_FAIRE || suivi.getStatut() == StatutCollecte.EN_COURS) {
                suivi.setStatut(StatutCollecte.TERMINEE);
                suivi.setDateFin(maintenant);
            }
            if (suivi.getStatut() == StatutCollecte.TERMINEE) {
                collectees.add(suivi.getDemandeId());
            }
        }
        tournee.setStatutTournee(StatutTournee.TERMINEE);
        tournee.setDateCloture(maintenant);
        tournee.noter("Tournée clôturée : " + collectees.size() + " verger(s) collecté(s), "
                + formaterKg(tournee.getQuantiteTotale()) + ".", true);
        Tournee sauvegardee = tourneeRepository.save(tournee);
        changerStatutVergers(collectees, StatutVerger.RECOLTE_TERMINEE);
        // RL09: the resources are free again for the next tournées.
        affectationService.terminerPourTournee(id);
        log.info("Tournée {} clôturée par le chef d'équipe {}", id, chefEquipeId);
        if (sauvegardee.getPressoirId() != null) {
            pressoirRepository.findById(sauvegardee.getPressoirId()).ifPresent(p -> notifierPressoir(p, "Livraison en route",
                    "La tournée du " + sauvegardee.getDatePrevue() + " est terminée : " + formaterKg(sauvegardee.getQuantiteTotale())
                            + " collectés arrivent à votre pressoir."));
        }
        return sauvegardee;
    }

    /**
     * The demandes a tournée may contain: existing, VALIDEE, listed once, and not
     * already in another tournée (tourneeIdAutorise: the tournée being edited).
     * Before this check, the same demande could be grouped into two tournées.
     */
    private List<DemandeRecolte> chargerDemandesPlanifiables(List<String> demandeIds, String tourneeIdAutorise) {
        if (demandeIds == null || demandeIds.isEmpty()) {
            throw new RequeteInvalideException("Sélectionnez au moins une demande de récolte.");
        }
        Set<String> uniques = new LinkedHashSet<>(demandeIds);
        if (uniques.size() != demandeIds.size()) {
            throw new RequeteInvalideException("Une même demande est sélectionnée plusieurs fois.");
        }
        // findAllById (one $in query) instead of findById in a loop (N round-trips).
        List<DemandeRecolte> demandes = demandeRecolteRepository.findAllById(uniques);
        if (demandes.size() != uniques.size()) {
            Set<String> trouvees = demandes.stream().map(DemandeRecolte::getId).collect(Collectors.toSet());
            List<String> manquantes = uniques.stream().filter(id -> !trouvees.contains(id)).toList();
            throw new RessourceIntrouvableException("Demandes introuvables: " + manquantes);
        }
        for (DemandeRecolte demande : demandes) {
            if (demande.getStatutRecolte() != StatutDemande.VALIDEE) {
                throw new ConflitMetierException("Seules les demandes VALIDEE peuvent être groupées dans une tournée: " + demande.getId());
            }
            if (demande.getTourneeId() != null && !demande.getTourneeId().equals(tourneeIdAutorise)) {
                throw new ConflitMetierException("Cette demande fait déjà partie d'une autre tournée: " + demande.getId());
            }
        }
        return demandes;
    }

    private Utilisateur exigerChefEquipeActif(String chefEquipeId) {
        Utilisateur chef = utilisateurRepository.findById(chefEquipeId)
                .orElseThrow(() -> new RessourceIntrouvableException("Chef d'équipe introuvable: " + chefEquipeId));
        if (!(chef instanceof ChefEquipe)) {
            throw new RequeteInvalideException("Ce compte n'est pas un chef d'équipe: " + chefEquipeId);
        }
        if (!Boolean.TRUE.equals(chef.getActif())) {
            throw new ConflitMetierException("Ce chef d'équipe est désactivé: " + chefEquipeId);
        }
        return chef;
    }

    private static void exigerDateNonPassee(LocalDate datePrevue) {
        if (datePrevue == null) {
            throw new RequeteInvalideException("La date prévue est obligatoire.");
        }
        if (datePrevue.isBefore(LocalDate.now())) {
            throw new RequeteInvalideException("La date prévue ne peut pas être dans le passé: " + datePrevue);
        }
    }

    private static double sommeEstimee(List<DemandeRecolte> demandes) {
        return demandes.stream().map(DemandeRecolte::getQuantiteEstimee).filter(Objects::nonNull)
                .mapToDouble(Double::doubleValue).sum();
    }

    /** Notifies every active responsable logistique; returns how many. */
    private int notifierLogistique(String titre, String message) {
        List<Utilisateur> logistique = utilisateurRepository.findActifsParClasse(ResponsableLogistique.class.getName());
        logistique.forEach(rl -> notificationService.envoyer(rl.getId(), titre, message, null));
        return logistique.size();
    }

    /** RP02: the destination must exist and still receive deliveries. */
    private Pressoir exigerPressoirOuvert(String pressoirId) {
        Pressoir pressoir = pressoirRepository.findById(pressoirId)
                .orElseThrow(() -> new RessourceIntrouvableException("Pressoir introuvable: " + pressoirId));
        if (pressoir.getStatutPressoir() == StatutPressoir.INDISPONIBLE) {
            throw new ConflitMetierException("Le pressoir " + pressoir.getNom() + " est indisponible : choisissez un autre pressoir.");
        }
        return pressoir;
    }

    private static String depassement(double quantite, double disponible) {
        return quantite > disponible
                ? " Attention : cela dépasse de " + Math.round(quantite - disponible) + " kg la capacité encore disponible ce jour-là."
                : "";
    }

    private void notifierPressoir(Pressoir pressoir, String titre, String message) {
        if (pressoir.getResponsableId() != null) {
            notificationService.envoyer(pressoir.getResponsableId(), titre, message, null);
        }
    }

    static String formaterKg(Double kg) {
        if (kg == null) {
            return "quantité non saisie";
        }
        return (kg == Math.rint(kg) ? String.valueOf(kg.longValue()) : String.valueOf(kg)) + " kg";
    }

    private void changerStatutVergers(List<String> demandeIds, StatutVerger statut) {
        List<DemandeRecolte> demandes = demandeRecolteRepository.findAllById(demandeIds);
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
