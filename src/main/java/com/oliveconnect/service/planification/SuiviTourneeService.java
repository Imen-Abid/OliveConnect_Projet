package com.oliveconnect.service.planification;

import com.oliveconnect.entity.enums.StatutCollecte;
import com.oliveconnect.entity.enums.StatutTournee;
import com.oliveconnect.entity.enums.StatutVerger;
import com.oliveconnect.entity.externe.MesureMaturite;
import com.oliveconnect.entity.planification.Affectation;
import com.oliveconnect.entity.planification.Ressource;
import com.oliveconnect.entity.planification.SuiviCollecte;
import com.oliveconnect.entity.planification.Tournee;
import com.oliveconnect.entity.utilisateurs.ResponsableCollecte;
import com.oliveconnect.entity.utilisateurs.Utilisateur;
import com.oliveconnect.entity.vergers.DemandeRecolte;
import com.oliveconnect.entity.vergers.Verger;
import com.oliveconnect.exception.AccesRefuseException;
import com.oliveconnect.exception.ConflitMetierException;
import com.oliveconnect.exception.RequeteInvalideException;
import com.oliveconnect.exception.RessourceIntrouvableException;
import com.oliveconnect.repository.externe.MesureMaturiteRepository;
import com.oliveconnect.repository.planification.AffectationRepository;
import com.oliveconnect.repository.planification.RessourceRepository;
import com.oliveconnect.repository.planification.TourneeRepository;
import com.oliveconnect.repository.utilisateurs.UtilisateurRepository;
import com.oliveconnect.repository.vergers.DemandeRecolteRepository;
import com.oliveconnect.repository.vergers.VergerRepository;
import com.oliveconnect.service.vergers.NotificationService;
import com.oliveconnect.service.vergers.VergerService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * The chef d'équipe's work on the ground, verger by verger:
 * CE03/CE04 (what to collect, where, the vergers' characteristics and the
 * resources), CE06 (progress and messages to the responsables collecte),
 * CE07 (quantity per verger) and CE08 (each verger's status).
 *
 * A chef d'équipe only sees and changes the tournées they direct; a
 * responsable collecte can read any (RC13 "Consulter l'avancement").
 */
@Slf4j
@Service
public class SuiviTourneeService {

    private final TourneeRepository tourneeRepository;
    private final DemandeRecolteRepository demandeRecolteRepository;
    private final VergerRepository vergerRepository;
    private final UtilisateurRepository utilisateurRepository;
    private final MesureMaturiteRepository mesureMaturiteRepository;
    private final AffectationRepository affectationRepository;
    private final RessourceRepository ressourceRepository;
    private final VergerService vergerService;
    private final NotificationService notificationService;

    public SuiviTourneeService(TourneeRepository tourneeRepository, DemandeRecolteRepository demandeRecolteRepository,
                               VergerRepository vergerRepository, UtilisateurRepository utilisateurRepository,
                               MesureMaturiteRepository mesureMaturiteRepository, AffectationRepository affectationRepository,
                               RessourceRepository ressourceRepository, VergerService vergerService,
                               NotificationService notificationService) {
        this.tourneeRepository = tourneeRepository;
        this.demandeRecolteRepository = demandeRecolteRepository;
        this.vergerRepository = vergerRepository;
        this.utilisateurRepository = utilisateurRepository;
        this.mesureMaturiteRepository = mesureMaturiteRepository;
        this.affectationRepository = affectationRepository;
        this.ressourceRepository = ressourceRepository;
        this.vergerService = vergerService;
        this.notificationService = notificationService;
    }

    /** One verger to collect, with everything the chef needs on the ground. */
    public record Collecte(SuiviCollecte suivi, DemandeRecolte demande, Verger verger, Utilisateur agriculteur,
                           MesureMaturite maturite) {
    }

    public record RessourceAffectee(Affectation affectation, Ressource ressource) {
    }

    public record Suivi(Tournee tournee, List<Collecte> collectes, List<RessourceAffectee> ressources) {
    }

    /**
     * CE03/CE04/CE06 for the chef d'équipe, RC13 for the responsable collecte.
     * chefEquipeId: the caller's id when the caller is a chef d'équipe (then the
     * tournée must be theirs), null for a responsable collecte.
     */
    public Suivi consulter(String tourneeId, String chefEquipeId) {
        Tournee tournee = trouver(tourneeId);
        if (chefEquipeId != null) {
            exigerChef(tournee, chefEquipeId);
        }
        List<SuiviCollecte> suivis = tournee.synchroniserSuivis();

        Map<String, DemandeRecolte> demandes = demandeRecolteRepository.findAllById(tournee.getDemandeIds()).stream()
                .collect(Collectors.toMap(DemandeRecolte::getId, Function.identity()));
        List<String> vergerIds = demandes.values().stream().map(DemandeRecolte::getVergerId).distinct().toList();
        Map<String, Verger> vergers = vergerRepository.findAllById(vergerIds).stream()
                .collect(Collectors.toMap(Verger::getId, Function.identity()));
        List<String> agriculteurIds = vergers.values().stream().map(Verger::getAgriculteurId)
                .filter(Objects::nonNull).distinct().toList();
        Map<String, Utilisateur> agriculteurs = utilisateurRepository.findAllById(agriculteurIds).stream()
                .collect(Collectors.toMap(Utilisateur::getId, Function.identity()));
        Map<String, MesureMaturite> maturites = vergerIds.stream()
                .map(id -> mesureMaturiteRepository.findFirstByVergerIdOrderByDateMesureDesc(id).orElse(null))
                .filter(Objects::nonNull)
                .collect(Collectors.toMap(MesureMaturite::getVergerId, Function.identity(), (a, b) -> a));

        List<Collecte> collectes = suivis.stream().map(s -> {
            DemandeRecolte demande = demandes.get(s.getDemandeId());
            Verger verger = demande != null ? vergers.get(demande.getVergerId()) : null;
            Utilisateur agriculteur = verger != null ? agriculteurs.get(verger.getAgriculteurId()) : null;
            MesureMaturite maturite = verger != null ? maturites.get(verger.getId()) : null;
            return new Collecte(s, demande, verger, agriculteur, maturite);
        }).toList();

        List<Affectation> affectations = affectationRepository.findByTourneeId(tourneeId);
        Map<String, Ressource> ressources = ressourceRepository.findAllById(
                        affectations.stream().map(Affectation::getRessourceId).distinct().toList()).stream()
                .collect(Collectors.toMap(Ressource::getId, Function.identity()));
        List<RessourceAffectee> affectees = affectations.stream()
                .map(a -> new RessourceAffectee(a, ressources.get(a.getRessourceId()))).toList();

        return new Suivi(tournee, collectes, affectees);
    }

    /** CE06/CE08: the team starts on a verger, which moves to EN_COURS_RECOLTE. */
    @Transactional
    public Tournee commencer(String tourneeId, String demandeId, String chefEquipeId) {
        Tournee tournee = tourneeEnCours(tourneeId, chefEquipeId);
        SuiviCollecte suivi = suiviOuEchouer(tournee, demandeId);
        if (suivi.getStatut() != StatutCollecte.A_FAIRE) {
            throw new ConflitMetierException("Cette collecte a déjà commencé ou est terminée.");
        }
        DemandeRecolte demande = demande(demandeId);
        suivi.setStatut(StatutCollecte.EN_COURS);
        suivi.setDateDebut(LocalDateTime.now());
        tournee.noter("Collecte commencée : " + nomVerger(demande) + ".", true);
        Tournee sauvegardee = tourneeRepository.save(tournee);
        vergerService.changerStatut(demande.getVergerId(), StatutVerger.EN_COURS_RECOLTE);
        return sauvegardee;
    }

    /**
     * CE07/CE08: a verger is done. Records its quantity (again, to correct it,
     * while the tournée is EN_COURS), moves the verger to RECOLTE_TERMINEE, sets
     * the tournée's collected total to the sum of its vergers' quantities and
     * tells the agriculteur.
     */
    @Transactional
    public Tournee terminer(String tourneeId, String demandeId, String chefEquipeId, Double quantite, String commentaire) {
        if (quantite == null || quantite < 0) {
            throw new RequeteInvalideException("La quantité récoltée doit être positive ou nulle.");
        }
        Tournee tournee = tourneeEnCours(tourneeId, chefEquipeId);
        SuiviCollecte suivi = suiviOuEchouer(tournee, demandeId);
        if (suivi.getStatut() == StatutCollecte.NON_REALISEE) {
            throw new ConflitMetierException("Cette collecte a été déclarée non réalisée.");
        }
        DemandeRecolte demande = demande(demandeId);
        boolean correction = suivi.getStatut() == StatutCollecte.TERMINEE;
        LocalDateTime maintenant = LocalDateTime.now();
        if (suivi.getDateDebut() == null) {
            suivi.setDateDebut(maintenant);
        }
        suivi.setStatut(StatutCollecte.TERMINEE);
        suivi.setDateFin(maintenant);
        suivi.setQuantiteRecoltee(quantite);
        suivi.setCommentaire(nettoyer(commentaire));
        if (tournee.getQuantiteEstimee() == null) {
            tournee.setQuantiteEstimee(tournee.getQuantiteTotale());
        }
        tournee.setQuantiteTotale(tournee.getSuivis().stream()
                .filter(s -> s.getStatut() == StatutCollecte.TERMINEE && s.getQuantiteRecoltee() != null)
                .mapToDouble(SuiviCollecte::getQuantiteRecoltee).sum());
        String verger = nomVerger(demande);
        tournee.noter((correction ? "Quantité corrigée : " : "Collecte terminée : ") + verger + ", "
                + TourneeService.formaterKg(quantite) + (suivi.getCommentaire() != null ? " (" + suivi.getCommentaire() + ")" : "") + ".", true);
        Tournee sauvegardee = tourneeRepository.save(tournee);
        vergerService.changerStatut(demande.getVergerId(), StatutVerger.RECOLTE_TERMINEE);
        if (!correction) {
            notificationService.envoyer(demande.getAgriculteurId(), "Récolte terminée",
                    "La récolte de votre verger « " + verger + " » est terminée : " + TourneeService.formaterKg(quantite) + " collectés.", null);
        }
        return sauvegardee;
    }

    /**
     * CE06: a verger that will not be collected in this tournée (access blocked,
     * olives not ready...). Only before it starts. Its demande goes back to the
     * responsable collecte's "à planifier" list and leaves the planned quantity;
     * the responsables collecte and the agriculteur are told.
     */
    @Transactional
    public Tournee declarerNonRealisee(String tourneeId, String demandeId, String chefEquipeId, String motif) {
        String raison = nettoyer(motif);
        if (raison == null) {
            throw new RequeteInvalideException("Indiquez pourquoi la collecte n'a pas pu être faite.");
        }
        Tournee tournee = tourneeEnCours(tourneeId, chefEquipeId);
        SuiviCollecte suivi = suiviOuEchouer(tournee, demandeId);
        if (suivi.getStatut() != StatutCollecte.A_FAIRE) {
            throw new ConflitMetierException("Seule une collecte pas encore commencée peut être déclarée non réalisée.");
        }
        DemandeRecolte demande = demande(demandeId);
        suivi.setStatut(StatutCollecte.NON_REALISEE);
        suivi.setDateFin(LocalDateTime.now());
        suivi.setCommentaire(raison);
        if (tournee.getQuantiteEstimee() == null) {
            tournee.setQuantiteEstimee(tournee.getQuantiteTotale());
        }
        double retiree = demande.getQuantiteEstimee() != null ? demande.getQuantiteEstimee() : 0;
        tournee.setQuantiteEstimee(Math.max(0, tournee.getQuantiteEstimee() - retiree));
        boolean aucuneQuantiteSaisie = tournee.getSuivis().stream().noneMatch(s -> s.getQuantiteRecoltee() != null);
        if (aucuneQuantiteSaisie) {
            // quantiteTotale is still the planned quantity: keep it in step.
            tournee.setQuantiteTotale(tournee.getQuantiteEstimee());
        }
        String verger = nomVerger(demande);
        tournee.noter("Collecte non réalisée : " + verger + " (" + raison + "). La demande est à replanifier.", true);
        Tournee sauvegardee = tourneeRepository.save(tournee);

        demande.setTourneeId(null);
        demandeRecolteRepository.save(demande);

        String message = "La collecte du verger « " + verger + " » prévue dans la tournée du " + tournee.getDatePrevue()
                + " n'a pas pu être faite : " + raison + ".";
        notifierResponsablesCollecte("Collecte à replanifier", message + " La demande est de nouveau à planifier.");
        notificationService.envoyer(demande.getAgriculteurId(), "Collecte reportée",
                message + " Elle sera replanifiée.", null);
        log.info("Collecte {} de la tournée {} déclarée non réalisée", demandeId, tourneeId);
        return sauvegardee;
    }

    /** CE06: a progress message from the chef d'équipe, sent to the responsables collecte. */
    public int envoyerPointAvancement(String tourneeId, String chefEquipeId, String message) {
        String texte = nettoyer(message);
        if (texte == null) {
            throw new RequeteInvalideException("Le message d'avancement est vide.");
        }
        Tournee tournee = tourneeEnCours(tourneeId, chefEquipeId);
        tournee.noter(texte, false);
        tourneeRepository.save(tournee);
        return notifierResponsablesCollecte("Avancement de la tournée du " + tournee.getDatePrevue(), texte);
    }

    private int notifierResponsablesCollecte(String titre, String message) {
        List<Utilisateur> responsables = utilisateurRepository.findActifsParClasse(ResponsableCollecte.class.getName());
        responsables.forEach(rc -> notificationService.envoyer(rc.getId(), titre, message, null));
        return responsables.size();
    }

    private Tournee tourneeEnCours(String tourneeId, String chefEquipeId) {
        Tournee tournee = trouver(tourneeId);
        exigerChef(tournee, chefEquipeId);
        if (tournee.getStatutTournee() != StatutTournee.EN_COURS) {
            throw new ConflitMetierException("La tournée doit être EN_COURS (démarrez-la d'abord).");
        }
        return tournee;
    }

    private static SuiviCollecte suiviOuEchouer(Tournee tournee, String demandeId) {
        return tournee.suiviDe(demandeId)
                .orElseThrow(() -> new RessourceIntrouvableException("Cette demande ne fait pas partie de la tournée: " + demandeId));
    }

    private DemandeRecolte demande(String demandeId) {
        return demandeRecolteRepository.findById(demandeId)
                .orElseThrow(() -> new RessourceIntrouvableException("Demande de récolte introuvable: " + demandeId));
    }

    private String nomVerger(DemandeRecolte demande) {
        return vergerRepository.findById(demande.getVergerId()).map(Verger::getNom).orElse(demande.getVergerId());
    }

    private Tournee trouver(String id) {
        return tourneeRepository.findById(id)
                .orElseThrow(() -> new RessourceIntrouvableException("Tournée introuvable: " + id));
    }

    private static void exigerChef(Tournee tournee, String chefEquipeId) {
        if (!tournee.getChefEquipeId().equals(chefEquipeId)) {
            throw new AccesRefuseException("Cette tournée n'est pas dirigée par ce chef d'équipe.");
        }
    }

    private static String nettoyer(String texte) {
        if (texte == null || texte.isBlank()) {
            return null;
        }
        String t = texte.strip();
        return t.length() > 500 ? t.substring(0, 500) : t;
    }
}
