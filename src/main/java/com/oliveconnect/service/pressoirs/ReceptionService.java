package com.oliveconnect.service.pressoirs;

import com.oliveconnect.entity.enums.QualiteOlives;
import com.oliveconnect.entity.enums.StatutReception;
import com.oliveconnect.entity.planification.Tournee;
import com.oliveconnect.entity.pressoirs.Pesee;
import com.oliveconnect.entity.pressoirs.Pressoir;
import com.oliveconnect.entity.pressoirs.Reception;
import com.oliveconnect.entity.vergers.DemandeRecolte;
import com.oliveconnect.exception.AccesRefuseException;
import com.oliveconnect.exception.ConflitMetierException;
import com.oliveconnect.exception.RessourceIntrouvableException;
import com.oliveconnect.repository.planification.TourneeRepository;
import com.oliveconnect.repository.pressoirs.PressoirRepository;
import com.oliveconnect.repository.pressoirs.ReceptionRepository;
import com.oliveconnect.repository.vergers.DemandeRecolteRepository;
import com.oliveconnect.service.vergers.NotificationService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.aggregation.Aggregation;
import org.springframework.data.mongodb.core.aggregation.AggregationResults;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Known gap, flagged rather than papered over: RP02 "Consulter les
 * livraisons prévues" would need to know, before a delivery arrives, which
 * pressoir a given Tournee is headed to. Neither the class diagram nor the
 * NoSQL doc gives Tournee a pressoirId -- only Reception links the two, and
 * a Reception is only created once the delivery actually happens (RP03).
 * There's no "expected deliveries" query this data model can honestly
 * support yet; adding one would mean inventing a field nobody specified, so
 * it's left undone rather than guessed at.
 */
@Slf4j
@Service
public class ReceptionService {

    private final ReceptionRepository receptionRepository;
    private final PressoirRepository pressoirRepository;
    private final TourneeRepository tourneeRepository;
    private final DemandeRecolteRepository demandeRecolteRepository;
    private final NotificationService notificationService;
    private final MongoTemplate mongoTemplate;

    public ReceptionService(ReceptionRepository receptionRepository, PressoirRepository pressoirRepository,
                             TourneeRepository tourneeRepository, DemandeRecolteRepository demandeRecolteRepository,
                             NotificationService notificationService, MongoTemplate mongoTemplate) {
        this.receptionRepository = receptionRepository;
        this.pressoirRepository = pressoirRepository;
        this.tourneeRepository = tourneeRepository;
        this.demandeRecolteRepository = demandeRecolteRepository;
        this.notificationService = notificationService;
        this.mongoTemplate = mongoTemplate;
    }

    /**
     * RP03/RP04/RP05/RP06 combined -- matches the diagram's single
     * Reception.confirmer(), since weight and quality are normally captured
     * together at the loading dock. Not @Transactional: this writes exactly
     * one Reception document (Pesee lives embedded inside it, step 5), and
     * single-document writes are already atomic in MongoDB -- there's no
     * cross-document consistency risk here to protect, unlike step 14's
     * affecter()/liberer().
     */
    public Reception confirmerReception(String pressoirId, String tourneeId, String responsablePressoirId,
                                         Double poidsBrut, Double poidsNet, QualiteOlives qualiteGlobale,
                                         Double tauxOlivesAbimees, Double tauxImpuretes, Double indiceMaturite,
                                         String observation) {
        Pressoir pressoir = pressoirRepository.findById(pressoirId)
                .orElseThrow(() -> new RessourceIntrouvableException("Pressoir introuvable: " + pressoirId));
        if (!pressoir.getResponsableId().equals(responsablePressoirId)) {
            throw new AccesRefuseException("Ce pressoir n'est pas géré par ce responsable.");
        }
        if (receptionRepository.findByTourneeId(tourneeId).isPresent()) {
            throw new ConflitMetierException("Cette tournée a déjà une réception enregistrée: " + tourneeId);
        }

        Reception reception = new Reception();
        reception.setPressoirId(pressoirId);
        reception.setTourneeId(tourneeId);
        reception.setResponsablePressoirId(responsablePressoirId);
        reception.setDateReception(LocalDateTime.now());
        reception.setStatutReception(StatutReception.CONFIRMEE);
        reception.setPoidsBrut(poidsBrut);
        reception.setPoidsNet(poidsNet);
        reception.setQuantiteRecue(poidsNet);
        reception.setQualiteGlobale(qualiteGlobale);
        reception.setTauxOlivesAbimees(tauxOlivesAbimees);
        reception.setTauxImpuretes(tauxImpuretes);
        reception.setIndiceMaturite(indiceMaturite);
        reception.setObservation(observation);
        reception.getPesees().add(nouvellePesee(poidsBrut, poidsNet));

        Reception sauvegardee = receptionRepository.save(reception);
        log.info("Réception {} confirmée au pressoir {} pour la tournée {} (poidsNet={})", sauvegardee.getId(), pressoir.getNom(), tourneeId, poidsNet);
        notifierAgriculteursDeLaTournee(tourneeId, "Réception confirmée au pressoir",
                "Les olives de votre tournée ont été réceptionnées au pressoir \"" + pressoir.getNom() + "\".");
        return sauvegardee;
    }

    /**
     * Reception "1" *-- "0..*" Pesee: a later, additional weighing of the
     * same delivery (e.g. a second benne arriving). Reception's own
     * poidsBrut/poidsNet are kept as the running total across every Pesee,
     * not just the first one -- an interpretation worth being explicit
     * about, the diagram doesn't spell out the aggregation rule.
     *
     * responsablePressoirId added now that this is reachable through the
     * Controller layer (step 21): every sibling write here
     * (enregistrerQualite/refuser) already checks ownership via
     * exigerResponsable -- this one was the odd one out, which would have
     * let any authenticated ResponsablePressoir add a weighing to ANY
     * pressoir's reception, not just their own.
     */
    public Reception ajouterPesee(String receptionId, String responsablePressoirId, Double poidsBrut, Double poidsNet) {
        Reception reception = trouverOuEchouer(receptionId);
        exigerResponsable(reception, responsablePressoirId);
        reception.getPesees().add(nouvellePesee(poidsBrut, poidsNet));
        double totalBrut = reception.getPesees().stream().mapToDouble(Pesee::getPoidsBrut).sum();
        double totalNet = reception.getPesees().stream().mapToDouble(Pesee::getPoidsNet).sum();
        reception.setPoidsBrut(totalBrut);
        reception.setPoidsNet(totalNet);
        reception.setQuantiteRecue(totalNet);
        return receptionRepository.save(reception);
    }

    /** RP06 standalone: quality assessed or corrected after the initial confirmation. */
    public Reception enregistrerQualite(String receptionId, String responsablePressoirId, QualiteOlives qualiteGlobale,
                                         Double tauxOlivesAbimees, Double tauxImpuretes) {
        Reception reception = trouverOuEchouer(receptionId);
        exigerResponsable(reception, responsablePressoirId);
        reception.setQualiteGlobale(qualiteGlobale);
        reception.setTauxOlivesAbimees(tauxOlivesAbimees);
        reception.setTauxImpuretes(tauxImpuretes);
        return receptionRepository.save(reception);
    }

    public Reception refuser(String receptionId, String responsablePressoirId) {
        Reception reception = trouverOuEchouer(receptionId);
        exigerResponsable(reception, responsablePressoirId);
        reception.setStatutReception(StatutReception.REFUSEE);
        Reception sauvegardee = receptionRepository.save(reception);
        log.warn("Réception {} refusée par le responsable {}", receptionId, responsablePressoirId);
        notifierAgriculteursDeLaTournee(reception.getTourneeId(), "Réception refusée au pressoir",
                "La réception de votre tournée a été refusée au pressoir.");
        return sauvegardee;
    }

    /** RP07 "Consulter l'historique des réceptions". */
    public List<Reception> listerHistorique(String pressoirId) {
        return receptionRepository.findByPressoirId(pressoirId);
    }

    public List<Reception> listerParStatut(StatutReception statut) {
        return receptionRepository.findByStatutReception(statut);
    }

    /**
     * RP10 "Consulter les performances": a real MongoDB aggregation (match +
     * group) computing totals/averages server-side, instead of pulling
     * every Reception into the JVM and summing in a loop -- the spec's
     * performance dashboard explicitly calls for "agrégation sur les
     * données massives", not application-side math.
     */
    public PerformancePressoir consulterPerformances(String pressoirId) {
        Aggregation aggregation = Aggregation.newAggregation(Reception.class,
                Aggregation.match(Criteria.where("pressoirId").is(pressoirId)
                        .and("statutReception").is(StatutReception.CONFIRMEE.name())),
                Aggregation.group()
                        .count().as("nombreReceptions")
                        .sum("poidsNet").as("quantiteTotale")
                        .avg("indiceMaturite").as("qualiteMoyenne")
        );
        AggregationResults<PerformancePressoir> resultats =
                mongoTemplate.aggregate(aggregation, Reception.class, PerformancePressoir.class);
        PerformancePressoir performance = resultats.getUniqueMappedResult();
        if (performance == null) {
            performance = new PerformancePressoir();
            performance.setNombreReceptions(0L);
            performance.setQuantiteTotale(0.0);
            performance.setQualiteMoyenne(0.0);
        }
        performance.setPressoirId(pressoirId);
        return performance;
    }

    private Pesee nouvellePesee(Double poidsBrut, Double poidsNet) {
        Pesee pesee = new Pesee();
        pesee.setId(UUID.randomUUID().toString());
        pesee.setPoidsBrut(poidsBrut);
        pesee.setPoidsNet(poidsNet);
        pesee.setDatePesee(LocalDateTime.now());
        return pesee;
    }

    private void notifierAgriculteursDeLaTournee(String tourneeId, String titre, String message) {
        Tournee tournee = tourneeRepository.findById(tourneeId).orElse(null);
        if (tournee == null) {
            return;
        }
        // findAllById (one $in query) instead of findById in a loop -- same N+1 fix as TourneeService.
        List<DemandeRecolte> demandes = demandeRecolteRepository.findAllById(tournee.getDemandeIds());
        Set<String> agriculteurIds = demandes.stream()
                .map(DemandeRecolte::getAgriculteurId)
                .collect(Collectors.toCollection(LinkedHashSet::new));
        agriculteurIds.forEach(agriculteurId -> notificationService.envoyer(agriculteurId, titre, message, null));
    }

    private void exigerResponsable(Reception reception, String responsablePressoirId) {
        if (!reception.getResponsablePressoirId().equals(responsablePressoirId)) {
            throw new AccesRefuseException("Cette réception n'est pas gérée par ce responsable.");
        }
    }

    private Reception trouverOuEchouer(String id) {
        return receptionRepository.findById(id)
                .orElseThrow(() -> new RessourceIntrouvableException("Réception introuvable: " + id));
    }
}
