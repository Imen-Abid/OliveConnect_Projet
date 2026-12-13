package com.oliveconnect.service.vergers;

import com.oliveconnect.entity.enums.StatutDemande;
import com.oliveconnect.entity.enums.StatutTournee;
import com.oliveconnect.entity.enums.TypeRecolte;
import com.oliveconnect.entity.planification.Tournee;
import com.oliveconnect.entity.vergers.DemandeRecolte;
import com.oliveconnect.entity.vergers.Verger;
import com.oliveconnect.exception.AccesRefuseException;
import com.oliveconnect.exception.ConflitMetierException;
import com.oliveconnect.exception.RessourceIntrouvableException;
import com.oliveconnect.repository.planification.TourneeRepository;
import com.oliveconnect.repository.vergers.DemandeRecolteRepository;
import com.oliveconnect.repository.vergers.VergerRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;

/**
 * Depends on TourneeRepository from the planification domain, not just this
 * one -- the first cross-domain Service dependency in the project. That's
 * expected: Services orchestrate business rules that don't respect package
 * boundaries ("a demande can't be modified once its tournee has started"),
 * even though each domain's repositories stay scoped to their own
 * collections. This deliberately depends on another domain's REPOSITORY,
 * not its Service (there's no TourneeService yet, and even once there is,
 * going repository-to-repository here avoids a Service-to-Service
 * dependency graph tangling up as more domains get wired together).
 */
@Service
public class DemandeRecolteService {

    private final DemandeRecolteRepository demandeRecolteRepository;
    private final VergerRepository vergerRepository;
    private final TourneeRepository tourneeRepository;
    private final NotificationService notificationService;

    public DemandeRecolteService(DemandeRecolteRepository demandeRecolteRepository,
                                  VergerRepository vergerRepository,
                                  TourneeRepository tourneeRepository,
                                  NotificationService notificationService) {
        this.demandeRecolteRepository = demandeRecolteRepository;
        this.vergerRepository = vergerRepository;
        this.tourneeRepository = tourneeRepository;
        this.notificationService = notificationService;
    }

    /** A05.1/A05.2 "Déclarer une récolte planifiée/urgente" -- same method, typeRecolte carries the distinction. */
    public DemandeRecolte declarerRecolte(String agriculteurId, String vergerId, LocalDate dateSouhaitee,
                                           Double quantiteEstimee, TypeRecolte typeRecolte, String commentaire) {
        Verger verger = vergerRepository.findById(vergerId)
                .orElseThrow(() -> new RessourceIntrouvableException("Verger introuvable: " + vergerId));
        if (!verger.getAgriculteurId().equals(agriculteurId)) {
            throw new AccesRefuseException("Ce verger n'appartient pas à cet agriculteur.");
        }

        DemandeRecolte demande = new DemandeRecolte();
        demande.setAgriculteurId(agriculteurId);
        demande.setVergerId(vergerId);
        demande.setDateDemande(LocalDate.now());
        demande.setDateSouhaitee(dateSouhaitee);
        demande.setQuantiteEstimee(quantiteEstimee);
        demande.setTypeRecolte(typeRecolte);
        demande.setCommentaire(commentaire);
        demande.setStatutRecolte(StatutDemande.EN_ATTENTE);
        return demandeRecolteRepository.save(demande);
    }

    /** A10.1 "Consulter le planning de collecte". */
    public List<DemandeRecolte> listerMesDemandes(String agriculteurId) {
        return demandeRecolteRepository.findByAgriculteurId(agriculteurId);
    }

    /** RC02 "Consulter les demandes". */
    public List<DemandeRecolte> listerEnAttente() {
        return demandeRecolteRepository.findByStatutRecolte(StatutDemande.EN_ATTENTE);
    }

    /** RC10 "Constituer les tournées": validated demandes not yet in any tournée. */
    public List<DemandeRecolte> listerAPlanifier() {
        return demandeRecolteRepository.findByStatutRecolteAndTourneeIdIsNull(StatutDemande.VALIDEE);
    }

    /** A10.2 "Modifier une demande de collecte". */
    public DemandeRecolte modifierDemande(String id, String agriculteurId, LocalDate nouvelleDateSouhaitee,
                                           Double nouvelleQuantite, String commentaire) {
        DemandeRecolte demande = trouverOuEchouer(id);
        exigerProprietaire(demande, agriculteurId);
        exigerTourneeNonDemarree(demande);
        demande.setDateSouhaitee(nouvelleDateSouhaitee);
        demande.setQuantiteEstimee(nouvelleQuantite);
        demande.setCommentaire(commentaire);
        return demandeRecolteRepository.save(demande);
    }

    /**
     * A10.3 "Annuler une collecte". Transactional on purpose, unlike
     * valider/refuser below: if this demande was already grouped into a
     * Tournee, cancelling it also has to remove it from
     * Tournee.demandeIds (step 4's denormalised list) -- both writes must
     * land together, or the tournee would keep listing a cancelled demande
     * as part of its load. That's a structurally broken reference, not just
     * a missed notification, which is the bar for reaching for
     * @Transactional here.
     */
    @Transactional
    public DemandeRecolte annulerDemande(String id, String agriculteurId) {
        DemandeRecolte demande = trouverOuEchouer(id);
        exigerProprietaire(demande, agriculteurId);
        exigerTourneeNonDemarree(demande);

        if (demande.getTourneeId() != null) {
            tourneeRepository.findById(demande.getTourneeId()).ifPresent(tournee -> {
                tournee.getDemandeIds().remove(id);
                tourneeRepository.save(tournee);
            });
        }

        demande.setStatutRecolte(StatutDemande.ANNULEE);
        return demandeRecolteRepository.save(demande);
    }

    /** RC04 "Valider une demande". */
    public DemandeRecolte valider(String id, String responsableCollecteId) {
        DemandeRecolte demande = trouverOuEchouer(id);
        exigerEnAttente(demande);
        demande.setResponsableCollecteId(responsableCollecteId);
        demande.setStatutRecolte(StatutDemande.VALIDEE);
        DemandeRecolte sauvegardee = demandeRecolteRepository.save(demande);
        notificationService.envoyer(demande.getAgriculteurId(), "Demande de récolte validée",
                "Votre demande de récolte du " + demande.getDateSouhaitee() + " a été acceptée.", null);
        return sauvegardee;
    }

    /** RC05 "Refuser une demande". */
    public DemandeRecolte refuser(String id, String responsableCollecteId) {
        DemandeRecolte demande = trouverOuEchouer(id);
        exigerEnAttente(demande);
        demande.setResponsableCollecteId(responsableCollecteId);
        demande.setStatutRecolte(StatutDemande.REFUSEE);
        DemandeRecolte sauvegardee = demandeRecolteRepository.save(demande);
        notificationService.envoyer(demande.getAgriculteurId(), "Demande de récolte refusée",
                "Votre demande de récolte du " + demande.getDateSouhaitee() + " a été refusée.", null);
        return sauvegardee;
    }

    private DemandeRecolte trouverOuEchouer(String id) {
        return demandeRecolteRepository.findById(id)
                .orElseThrow(() -> new RessourceIntrouvableException("Demande introuvable: " + id));
    }

    private void exigerProprietaire(DemandeRecolte demande, String agriculteurId) {
        if (!demande.getAgriculteurId().equals(agriculteurId)) {
            throw new AccesRefuseException("Cette demande n'appartient pas à cet agriculteur.");
        }
    }

    private void exigerEnAttente(DemandeRecolte demande) {
        if (demande.getStatutRecolte() != StatutDemande.EN_ATTENTE) {
            throw new ConflitMetierException("Cette demande a déjà été traitée.");
        }
    }

    /** Spec: "peut, avant le démarrage de la tournée, la consulter, la modifier ou l'annuler." */
    private void exigerTourneeNonDemarree(DemandeRecolte demande) {
        if (demande.getTourneeId() == null) {
            return;
        }
        Tournee tournee = tourneeRepository.findById(demande.getTourneeId()).orElse(null);
        if (tournee != null && tournee.getStatutTournee() != StatutTournee.PLANIFIEE) {
            throw new ConflitMetierException("La tournée a déjà démarré, cette demande ne peut plus être modifiée ou annulée.");
        }
    }
}
