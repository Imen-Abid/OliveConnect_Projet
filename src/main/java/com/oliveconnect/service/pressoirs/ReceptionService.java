package com.oliveconnect.service.pressoirs;

import com.oliveconnect.entity.enums.QualiteOlives;
import com.oliveconnect.entity.enums.StatutReception;
import com.oliveconnect.entity.enums.StatutTournee;
import com.oliveconnect.entity.planification.Tournee;
import com.oliveconnect.entity.pressoirs.Pesee;
import com.oliveconnect.entity.pressoirs.Pressoir;
import com.oliveconnect.entity.pressoirs.Reception;
import com.oliveconnect.entity.utilisateurs.ResponsableCollecte;
import com.oliveconnect.entity.vergers.DemandeRecolte;
import com.oliveconnect.entity.vergers.Verger;
import com.oliveconnect.exception.AccesRefuseException;
import com.oliveconnect.exception.ConflitMetierException;
import com.oliveconnect.exception.RequeteInvalideException;
import com.oliveconnect.exception.RessourceIntrouvableException;
import com.oliveconnect.repository.planification.TourneeRepository;
import com.oliveconnect.repository.pressoirs.PressoirRepository;
import com.oliveconnect.repository.pressoirs.ReceptionRepository;
import com.oliveconnect.repository.utilisateurs.UtilisateurRepository;
import com.oliveconnect.repository.vergers.DemandeRecolteRepository;
import com.oliveconnect.repository.vergers.VergerRepository;
import com.oliveconnect.service.vergers.NotificationService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.aggregation.Aggregation;
import org.springframework.data.mongodb.core.aggregation.AggregationResults;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * RP03-RP07 and RP10: receiving a tournée's olives at the pressoir. A tournée is
 * received once (one Reception), possibly in several weighings (one per benne or
 * per verger, RP04/RP05).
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
    private final UtilisateurRepository utilisateurRepository;
    private final VergerRepository vergerRepository;

    public ReceptionService(ReceptionRepository receptionRepository, PressoirRepository pressoirRepository,
                             TourneeRepository tourneeRepository, DemandeRecolteRepository demandeRecolteRepository,
                             NotificationService notificationService, MongoTemplate mongoTemplate,
                             UtilisateurRepository utilisateurRepository, VergerRepository vergerRepository) {
        this.receptionRepository = receptionRepository;
        this.pressoirRepository = pressoirRepository;
        this.tourneeRepository = tourneeRepository;
        this.demandeRecolteRepository = demandeRecolteRepository;
        this.notificationService = notificationService;
        this.mongoTemplate = mongoTemplate;
        this.utilisateurRepository = utilisateurRepository;
        this.vergerRepository = vergerRepository;
    }

    /** One weighing typed at the dock; demandeId names the verger (RP04), null for a whole benne. */
    public record PeseeSaisie(String demandeId, Double poidsBrut, Double poidsNet) {
    }

    public Reception confirmerReception(String pressoirId, String tourneeId, String responsablePressoirId,
                                         Double poidsBrut, Double poidsNet, QualiteOlives qualiteGlobale,
                                         Double tauxOlivesAbimees, Double tauxImpuretes, Double indiceMaturite,
                                         String observation) {
        return confirmerReception(pressoirId, tourneeId, responsablePressoirId, poidsBrut, poidsNet, null,
                qualiteGlobale, tauxOlivesAbimees, tauxImpuretes, indiceMaturite, observation);
    }

    /**
     * RP03 "Confirmer la réception" + RP04 "Identifier" + RP05 "Poids" + RP06 "Qualité".
     * The tournée must exist, be on its way (EN_COURS) or finished, and head to this
     * pressoir; an old tournée planned without destination is attached to it. Either
     * the total weights or one weighing per verger are given.
     */
    public Reception confirmerReception(String pressoirId, String tourneeId, String responsablePressoirId,
                                         Double poidsBrut, Double poidsNet, List<PeseeSaisie> pesees,
                                         QualiteOlives qualiteGlobale, Double tauxOlivesAbimees, Double tauxImpuretes,
                                         Double indiceMaturite, String observation) {
        Pressoir pressoir = pressoirRepository.findById(pressoirId)
                .orElseThrow(() -> new RessourceIntrouvableException("Pressoir introuvable: " + pressoirId));
        if (!pressoir.getResponsableId().equals(responsablePressoirId)) {
            throw new AccesRefuseException("Ce pressoir n'est pas géré par ce responsable.");
        }
        Tournee tournee = tourneeRepository.findById(tourneeId)
                .orElseThrow(() -> new RessourceIntrouvableException("Aucune tournée ne correspond à cette livraison: " + tourneeId));
        if (receptionRepository.findByTourneeId(tourneeId).isPresent()) {
            throw new ConflitMetierException("Cette tournée a déjà une réception enregistrée: " + tourneeId);
        }
        StatutTournee statut = tournee.getStatutTournee();
        if (statut != StatutTournee.EN_COURS && statut != StatutTournee.TERMINEE) {
            throw new ConflitMetierException(statut == StatutTournee.ANNULEE
                    ? "Cette tournée a été annulée : il n'y a rien à réceptionner."
                    : "La tournée du " + tournee.getDatePrevue() + " n'a pas encore commencé : sa livraison ne peut pas être réceptionnée.");
        }
        if (tournee.getPressoirId() != null && !tournee.getPressoirId().equals(pressoirId)) {
            throw new ConflitMetierException("Cette tournée est destinée à un autre pressoir.");
        }
        validerTaux(tauxOlivesAbimees, "olives abîmées");
        validerTaux(tauxImpuretes, "impuretés");

        List<Pesee> lignes = new ArrayList<>();
        if (pesees != null && !pesees.isEmpty()) {
            for (PeseeSaisie p : pesees) {
                lignes.add(nouvellePesee(tournee, p.demandeId(), p.poidsBrut(), p.poidsNet()));
            }
        } else {
            if (poidsBrut == null || poidsNet == null) {
                throw new RequeteInvalideException("Saisissez le poids brut et le poids net, ou une pesée par verger.");
            }
            lignes.add(nouvellePesee(tournee, null, poidsBrut, poidsNet));
        }

        Reception reception = new Reception();
        reception.setPressoirId(pressoirId);
        reception.setTourneeId(tourneeId);
        reception.setResponsablePressoirId(responsablePressoirId);
        reception.setDateReception(LocalDateTime.now());
        reception.setStatutReception(StatutReception.CONFIRMEE);
        reception.setQualiteGlobale(qualiteGlobale);
        reception.setTauxOlivesAbimees(tauxOlivesAbimees);
        reception.setTauxImpuretes(tauxImpuretes);
        reception.setIndiceMaturite(indiceMaturite);
        reception.setObservation(observation);
        reception.setQuantiteAnnoncee(CapacitePressoirService.quantiteAnnoncee(tournee));
        reception.getPesees().addAll(lignes);
        recalculerTotaux(reception);

        if (tournee.getPressoirId() == null) {
            tournee.setPressoirId(pressoirId);
            tourneeRepository.save(tournee);
        }
        Reception sauvegardee = receptionRepository.save(reception);
        log.info("Réception {} confirmée au pressoir {} pour la tournée {} (poidsNet={})", sauvegardee.getId(), pressoir.getNom(), tourneeId,
                sauvegardee.getPoidsNet());
        notifierReception(pressoir, tournee, sauvegardee);
        return sauvegardee;
    }

    public Reception ajouterPesee(String receptionId, String responsablePressoirId, Double poidsBrut, Double poidsNet) {
        return ajouterPesee(receptionId, responsablePressoirId, poidsBrut, poidsNet, null);
    }

    /**
     * RP05: a further weighing of the same delivery (another benne, or one more verger).
     * The reception's poidsBrut/poidsNet stay the total of every pesée.
     */
    public Reception ajouterPesee(String receptionId, String responsablePressoirId, Double poidsBrut, Double poidsNet,
                                  String demandeId) {
        Reception reception = trouverOuEchouer(receptionId);
        exigerResponsable(reception, responsablePressoirId);
        if (reception.getStatutReception() == StatutReception.REFUSEE) {
            throw new ConflitMetierException("Cette livraison a été refusée : on ne peut plus y ajouter de pesée.");
        }
        Tournee tournee = reception.getTourneeId() != null ? tourneeRepository.findById(reception.getTourneeId()).orElse(null) : null;
        reception.getPesees().add(nouvellePesee(tournee, demandeId, poidsBrut, poidsNet));
        recalculerTotaux(reception);
        return receptionRepository.save(reception);
    }

    /** RP06 standalone: quality assessed or corrected after the initial confirmation. */
    public Reception enregistrerQualite(String receptionId, String responsablePressoirId, QualiteOlives qualiteGlobale,
                                         Double tauxOlivesAbimees, Double tauxImpuretes) {
        Reception reception = trouverOuEchouer(receptionId);
        exigerResponsable(reception, responsablePressoirId);
        validerTaux(tauxOlivesAbimees, "olives abîmées");
        validerTaux(tauxImpuretes, "impuretés");
        reception.setQualiteGlobale(qualiteGlobale);
        reception.setTauxOlivesAbimees(tauxOlivesAbimees);
        reception.setTauxImpuretes(tauxImpuretes);
        return receptionRepository.save(reception);
    }

    public Reception refuser(String receptionId, String responsablePressoirId) {
        return refuser(receptionId, responsablePressoirId, null);
    }

    public Reception refuser(String receptionId, String responsablePressoirId, String motif) {
        Reception reception = trouverOuEchouer(receptionId);
        exigerResponsable(reception, responsablePressoirId);
        reception.setStatutReception(StatutReception.REFUSEE);
        reception.setMotifRefus(motif == null || motif.isBlank() ? null : motif.trim());
        Reception sauvegardee = receptionRepository.save(reception);
        log.warn("Réception {} refusée par le responsable {}", receptionId, responsablePressoirId);
        String raison = sauvegardee.getMotifRefus() != null ? " Motif : " + sauvegardee.getMotifRefus() + "." : "";
        String pressoir = pressoirRepository.findById(reception.getPressoirId()).map(Pressoir::getNom).orElse("le pressoir");
        Tournee tournee = reception.getTourneeId() != null ? tourneeRepository.findById(reception.getTourneeId()).orElse(null) : null;
        notifierAgriculteursDeLaTournee(reception.getTourneeId(), "Réception refusée au pressoir",
                "La réception de votre tournée a été refusée au pressoir." + raison);
        String message = "La livraison de la tournée" + (tournee != null ? " du " + tournee.getDatePrevue() : "")
                + " a été refusée par " + pressoir + "." + raison;
        notifierResponsablesCollecte("Livraison refusée", message);
        if (tournee != null && tournee.getChefEquipeId() != null) {
            notificationService.envoyer(tournee.getChefEquipeId(), "Livraison refusée", message, null);
        }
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

    public record JourActivite(LocalDate date, double quantiteNette, long receptions) {
    }

    /**
     * RP10 over a period. Rates are percentages; ecartAnnonce compares the net weight
     * with what the tournées announced (null when nothing was announced);
     * tauxOccupation is the net weight over the capacity of every day of the period.
     */
    public record Bilan(LocalDate debut, LocalDate fin, long jours, long nombreReceptions, long nombreRefusees,
                        double tauxRefus, double quantiteNette, double poidsBrut, double tauxTare,
                        Double quantiteAnnoncee, Double ecartAnnonce, Double maturiteMoyenne,
                        Double tauxAbimeesMoyen, Double tauxImpuretesMoyen,
                        Map<QualiteOlives, Double> kgParQualite, Map<QualiteOlives, Long> receptionsParQualite,
                        double capaciteSurPeriode, double tauxOccupation, List<JourActivite> parJour) {
    }

    public Bilan bilan(Pressoir pressoir, LocalDate debut, LocalDate fin) {
        if (fin.isBefore(debut)) {
            throw new RequeteInvalideException("La date de fin doit suivre la date de début.");
        }
        long jours = ChronoUnit.DAYS.between(debut, fin) + 1;
        if (jours > 366) {
            throw new RequeteInvalideException("La période ne peut pas dépasser un an.");
        }
        List<Reception> toutes = receptionRepository.findDuPressoirEntre(pressoir.getId(), debut.atStartOfDay(),
                fin.plusDays(1).atStartOfDay());
        List<Reception> acceptees = toutes.stream().filter(r -> r.getStatutReception() == StatutReception.CONFIRMEE
                || r.getStatutReception() == StatutReception.TERMINEE).toList();
        long refusees = toutes.stream().filter(r -> r.getStatutReception() == StatutReception.REFUSEE).count();

        double net = acceptees.stream().mapToDouble(r -> valeur(r.getPoidsNet())).sum();
        double brut = acceptees.stream().mapToDouble(r -> valeur(r.getPoidsBrut())).sum();
        List<Reception> annoncees = acceptees.stream().filter(r -> r.getQuantiteAnnoncee() != null && r.getQuantiteAnnoncee() > 0).toList();
        Double annonce = annoncees.isEmpty() ? null : annoncees.stream().mapToDouble(Reception::getQuantiteAnnoncee).sum();
        Double ecart = annonce == null ? null
                : arrondi((annoncees.stream().mapToDouble(r -> valeur(r.getPoidsNet())).sum() - annonce) * 100 / annonce);

        Map<QualiteOlives, Double> kg = new EnumMap<>(QualiteOlives.class);
        Map<QualiteOlives, Long> nombre = new EnumMap<>(QualiteOlives.class);
        for (QualiteOlives q : QualiteOlives.values()) {
            kg.put(q, acceptees.stream().filter(r -> r.getQualiteGlobale() == q).mapToDouble(r -> valeur(r.getPoidsNet())).sum());
            nombre.put(q, acceptees.stream().filter(r -> r.getQualiteGlobale() == q).count());
        }
        Map<LocalDate, List<Reception>> parDate = acceptees.stream().filter(r -> r.getDateReception() != null)
                .collect(Collectors.groupingBy(r -> r.getDateReception().toLocalDate(), TreeMap::new, Collectors.toList()));
        List<JourActivite> parJour = new ArrayList<>();
        for (LocalDate d = debut; !d.isAfter(fin); d = d.plusDays(1)) {
            List<Reception> duJour = parDate.getOrDefault(d, List.of());
            parJour.add(new JourActivite(d, duJour.stream().mapToDouble(r -> valeur(r.getPoidsNet())).sum(), duJour.size()));
        }
        double capacite = valeur(pressoir.getCapaciteTotale()) * jours;
        long total = acceptees.size() + refusees;
        return new Bilan(debut, fin, jours, acceptees.size(), refusees, total == 0 ? 0 : arrondi(refusees * 100.0 / total),
                net, brut, brut == 0 ? 0 : arrondi((brut - net) * 100 / brut), annonce, ecart,
                moyenne(acceptees, Reception::getIndiceMaturite), moyenne(acceptees, Reception::getTauxOlivesAbimees),
                moyenne(acceptees, Reception::getTauxImpuretes), kg, nombre, capacite,
                capacite == 0 ? 0 : arrondi(net * 100 / capacite), parJour);
    }

    private static double valeur(Double d) {
        return d != null ? d : 0;
    }

    private static double arrondi(double d) {
        return Math.round(d * 10) / 10.0;
    }

    private static Double moyenne(List<Reception> receptions, java.util.function.Function<Reception, Double> champ) {
        var valeurs = receptions.stream().map(champ).filter(Objects::nonNull).mapToDouble(Double::doubleValue).summaryStatistics();
        return valeurs.getCount() == 0 ? null : arrondi(valeurs.getAverage());
    }

    /** RP05/RP06: net ≤ brut, both positive; the verger, when given, must belong to the tournée. */
    private Pesee nouvellePesee(Tournee tournee, String demandeId, Double poidsBrut, Double poidsNet) {
        if (poidsBrut == null || poidsNet == null || poidsBrut <= 0 || poidsNet <= 0) {
            throw new RequeteInvalideException("Les poids brut et net doivent être positifs.");
        }
        if (poidsNet > poidsBrut) {
            throw new RequeteInvalideException("Le poids net (" + poidsNet + " kg) ne peut pas dépasser le poids brut ("
                    + poidsBrut + " kg).");
        }
        String demande = demandeId == null || demandeId.isBlank() ? null : demandeId;
        if (demande != null && (tournee == null || (!tournee.getDemandeIds().contains(demande)
                && tournee.suiviDe(demande).isEmpty()))) {
            throw new RequeteInvalideException("Ce verger ne fait pas partie de la tournée livrée.");
        }
        Pesee pesee = new Pesee();
        pesee.setId(UUID.randomUUID().toString());
        pesee.setPoidsBrut(poidsBrut);
        pesee.setPoidsNet(poidsNet);
        pesee.setDemandeId(demande);
        pesee.setDatePesee(LocalDateTime.now());
        return pesee;
    }

    private static void recalculerTotaux(Reception reception) {
        double brut = reception.getPesees().stream().mapToDouble(Pesee::getPoidsBrut).sum();
        double net = reception.getPesees().stream().mapToDouble(Pesee::getPoidsNet).sum();
        reception.setPoidsBrut(brut);
        reception.setPoidsNet(net);
        reception.setQuantiteRecue(net);
    }

    private static void validerTaux(Double taux, String libelle) {
        if (taux != null && (taux < 0 || taux > 100)) {
            throw new RequeteInvalideException("Le taux d'" + libelle + " doit être compris entre 0 et 100 %.");
        }
    }

    /**
     * Agriculteurs are told what their own verger weighed when it was weighed
     * separately; the responsables collecte and the chef d'équipe get the total and
     * how far it is from what the tournée announced.
     */
    private void notifierReception(Pressoir pressoir, Tournee tournee, Reception reception) {
        List<DemandeRecolte> demandes = demandeRecolteRepository.findAllById(tournee.getDemandeIds());
        Map<String, String> nomsVergers = vergerRepository.findAllById(
                        demandes.stream().map(DemandeRecolte::getVergerId).filter(Objects::nonNull).distinct().toList())
                .stream().collect(Collectors.toMap(Verger::getId, Verger::getNom, (x, y) -> x));
        String qualite = reception.getQualiteGlobale() != null ? ", qualité " + reception.getQualiteGlobale().name().toLowerCase() : "";
        Map<String, List<String>> parAgriculteur = new LinkedHashMap<>();
        for (DemandeRecolte d : demandes) {
            double net = reception.getPesees().stream().filter(p -> d.getId().equals(p.getDemandeId()))
                    .mapToDouble(Pesee::getPoidsNet).sum();
            String verger = nomsVergers.getOrDefault(d.getVergerId(), "votre verger");
            parAgriculteur.computeIfAbsent(d.getAgriculteurId(), k -> new ArrayList<>())
                    .add(net > 0 ? Math.round(net) + " kg nets pour " + verger : null);
        }
        parAgriculteur.forEach((agriculteurId, lignes) -> {
            List<String> pesees = lignes.stream().filter(Objects::nonNull).toList();
            String detail = pesees.isEmpty() ? "" : " : " + String.join(", ", pesees);
            notificationService.envoyer(agriculteurId, "Réception confirmée au pressoir",
                    "Vos olives ont été réceptionnées par " + pressoir.getNom() + detail + qualite + ".", null);
        });

        double annonce = reception.getQuantiteAnnoncee() != null ? reception.getQuantiteAnnoncee() : 0;
        String ecart = annonce > 0
                ? " (annoncé " + Math.round(annonce) + " kg, écart " + String.format(Locale.FRANCE, "%+.1f", (reception.getPoidsNet() - annonce) * 100 / annonce) + " %)"
                : "";
        String message = "Tournée du " + tournee.getDatePrevue() + " réceptionnée par " + pressoir.getNom() + " : "
                + Math.round(reception.getPoidsNet()) + " kg nets" + ecart + qualite + ".";
        notifierResponsablesCollecte("Livraison réceptionnée", message);
        if (tournee.getChefEquipeId() != null) {
            notificationService.envoyer(tournee.getChefEquipeId(), "Livraison réceptionnée", message, null);
        }
    }

    private void notifierResponsablesCollecte(String titre, String message) {
        utilisateurRepository.findActifsParClasse(ResponsableCollecte.class.getName())
                .forEach(rc -> notificationService.envoyer(rc.getId(), titre, message, null));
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
