package com.oliveconnect.service.vergers;

import com.oliveconnect.entity.enums.StatutDemande;
import com.oliveconnect.entity.enums.StatutVerger;
import com.oliveconnect.entity.enums.TypeRecolte;
import com.oliveconnect.entity.externe.MesureMaturite;
import com.oliveconnect.entity.vergers.DemandeRecolte;
import com.oliveconnect.entity.vergers.Verger;
import com.oliveconnect.repository.externe.MesureMaturiteRepository;
import com.oliveconnect.repository.utilisateurs.UtilisateurRepository;
import com.oliveconnect.repository.vergers.DemandeRecolteRepository;
import com.oliveconnect.repository.vergers.VergerRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * RC08 "Prioriser les vergers" -- rank vergers by maturity, urgency and
 * constraints -- and the order the ResponsableCollecte reviews demandes in
 * (RC02/RC03), plus the display names those screens need instead of ids.
 *
 * The score is deliberately simple and explained: every point comes with a
 * "motif" the RC can read, so the ranking is a decision aid, not a black box.
 */
@Service
public class PrioriteService {

    /** Same threshold as the automatic MATURITE alerte (ImportService). */
    static final double SEUIL_MATURITE_OPTIMALE = 85.0;
    private static final List<StatutDemande> STATUTS_OUVERTS = List.of(StatutDemande.EN_ATTENTE, StatutDemande.VALIDEE);

    private final VergerRepository vergerRepository;
    private final DemandeRecolteRepository demandeRecolteRepository;
    private final MesureMaturiteRepository mesureMaturiteRepository;
    private final UtilisateurRepository utilisateurRepository;
    private final Clock horloge;

    @Autowired
    public PrioriteService(VergerRepository vergerRepository, DemandeRecolteRepository demandeRecolteRepository,
                           MesureMaturiteRepository mesureMaturiteRepository, UtilisateurRepository utilisateurRepository) {
        this(vergerRepository, demandeRecolteRepository, mesureMaturiteRepository, utilisateurRepository, Clock.systemDefaultZone());
    }

    PrioriteService(VergerRepository vergerRepository, DemandeRecolteRepository demandeRecolteRepository,
                    MesureMaturiteRepository mesureMaturiteRepository, UtilisateurRepository utilisateurRepository, Clock horloge) {
        this.vergerRepository = vergerRepository;
        this.demandeRecolteRepository = demandeRecolteRepository;
        this.mesureMaturiteRepository = mesureMaturiteRepository;
        this.utilisateurRepository = utilisateurRepository;
        this.horloge = horloge;
    }

    /** A demande with what the RC needs to judge it (RC03): where, whose, and how ripe. */
    public record DemandeEnrichie(DemandeRecolte demande, String vergerNom, String agriculteurNom, Double indiceMaturite) {
    }

    /** One verger's place in the RC08 ranking, with the reasons behind its score. */
    public record PrioriteVerger(Verger verger, String agriculteurNom, Double indiceMaturite, LocalDateTime dateMesure,
                                 int demandesEnAttente, int demandesAPlanifier, int demandesUrgentes,
                                 double quantiteOuverte, LocalDate prochaineDateSouhaitee, int score, List<String> motifs) {
    }

    /**
     * Demandes in review order: URGENTE first, then the ripest verger, then the
     * earliest wished date. Used for both "en attente" (RC02) and "à planifier" (RC10).
     */
    public List<DemandeEnrichie> enrichirEtTrier(List<DemandeRecolte> demandes) {
        return enrichir(demandes).stream()
                .sorted(Comparator
                        .comparing((DemandeEnrichie d) -> d.demande().getTypeRecolte() != TypeRecolte.URGENTE)
                        .thenComparing(DemandeEnrichie::indiceMaturite, Comparator.nullsLast(Comparator.reverseOrder()))
                        .thenComparing(d -> d.demande().getDateSouhaitee(), Comparator.nullsLast(Comparator.naturalOrder())))
                .toList();
    }

    /** Same enrichment, order kept (e.g. the demandes of one tournée). */
    public List<DemandeEnrichie> enrichir(List<DemandeRecolte> demandes) {
        Map<String, Verger> vergers = vergersParId(demandes.stream().map(DemandeRecolte::getVergerId).toList());
        Map<String, String> agriculteurs = nomsUtilisateurs(demandes.stream().map(DemandeRecolte::getAgriculteurId).toList());
        Map<String, Double> maturites = dernieresMaturites(vergers.keySet());
        return demandes.stream()
                .map(d -> new DemandeEnrichie(d,
                        Optional.ofNullable(vergers.get(d.getVergerId())).map(Verger::getNom).orElse(null),
                        agriculteurs.get(d.getAgriculteurId()),
                        maturites.get(d.getVergerId())))
                .toList();
    }

    /**
     * RC08. Every verger still to harvest (not RECOLTE_TERMINEE), highest score first:
     *  - +40 per open URGENTE demande (urgency),
     *  - up to +50 for maturity (half the latest indice; "optimale" from 85 %),
     *  - +30 when an open demande's wished date is within 2 days or past, +15 within a week (constraints),
     *  - +5 per open demande.
     */
    public List<PrioriteVerger> prioriserVergers() {
        List<Verger> vergers = vergerRepository.findAll().stream()
                .filter(v -> v.getStatutVerger() != StatutVerger.RECOLTE_TERMINEE)
                .toList();
        Map<String, List<DemandeRecolte>> ouvertes = demandeRecolteRepository.findByStatutRecolteIn(STATUTS_OUVERTS).stream()
                // A validated demande already in a tournée is being handled: not "open" for prioritisation.
                .filter(d -> d.getStatutRecolte() == StatutDemande.EN_ATTENTE || d.getTourneeId() == null)
                .collect(Collectors.groupingBy(DemandeRecolte::getVergerId));
        Map<String, String> agriculteurs = nomsUtilisateurs(vergers.stream().map(Verger::getAgriculteurId).toList());
        LocalDate aujourdhui = LocalDate.now(horloge);

        List<PrioriteVerger> resultat = new ArrayList<>();
        for (Verger verger : vergers) {
            List<DemandeRecolte> demandes = ouvertes.getOrDefault(verger.getId(), List.of());
            Optional<MesureMaturite> maturite = mesureMaturiteRepository.findFirstByVergerIdOrderByDateMesureDesc(verger.getId());
            resultat.add(evaluer(verger, agriculteurs.get(verger.getAgriculteurId()), demandes, maturite.orElse(null), aujourdhui));
        }
        resultat.sort(Comparator.comparingInt(PrioriteVerger::score).reversed()
                .thenComparing(PrioriteVerger::indiceMaturite, Comparator.nullsLast(Comparator.reverseOrder())));
        return resultat;
    }

    PrioriteVerger evaluer(Verger verger, String agriculteurNom, List<DemandeRecolte> demandes,
                           MesureMaturite maturite, LocalDate aujourdhui) {
        List<String> motifs = new ArrayList<>();
        int score = 0;

        int urgentes = (int) demandes.stream().filter(d -> d.getTypeRecolte() == TypeRecolte.URGENTE).count();
        if (urgentes > 0) {
            score += 40 * urgentes;
            motifs.add(urgentes + " demande(s) urgente(s)");
        }

        Double indice = maturite != null ? maturite.getIndiceMaturite() : null;
        if (indice != null) {
            score += (int) Math.round(indice / 2);
            if (indice >= SEUIL_MATURITE_OPTIMALE) {
                motifs.add("Maturité optimale (" + Math.round(indice) + " %)");
            }
        }

        LocalDate prochaine = demandes.stream().map(DemandeRecolte::getDateSouhaitee).filter(Objects::nonNull)
                .min(Comparator.naturalOrder()).orElse(null);
        if (prochaine != null) {
            long jours = ChronoUnit.DAYS.between(aujourdhui, prochaine);
            if (jours < 0) {
                score += 30;
                motifs.add("Date souhaitée dépassée (" + prochaine + ")");
            } else if (jours <= 2) {
                score += 30;
                motifs.add("Date souhaitée imminente (" + prochaine + ")");
            } else if (jours <= 7) {
                score += 15;
                motifs.add("Date souhaitée sous 7 jours (" + prochaine + ")");
            }
        }

        score += 5 * demandes.size();
        if (demandes.isEmpty() && indice != null && indice >= SEUIL_MATURITE_OPTIMALE) {
            motifs.add("Mûr mais aucune demande de récolte");
        }
        if (verger.getStatutVerger() == StatutVerger.EN_COURS_RECOLTE) {
            motifs.add("Récolte en cours");
        }

        int enAttente = (int) demandes.stream().filter(d -> d.getStatutRecolte() == StatutDemande.EN_ATTENTE).count();
        double quantite = demandes.stream().map(DemandeRecolte::getQuantiteEstimee).filter(Objects::nonNull)
                .mapToDouble(Double::doubleValue).sum();
        return new PrioriteVerger(verger, agriculteurNom, indice, maturite != null ? maturite.getDateMesure() : null,
                enAttente, demandes.size() - enAttente, urgentes, quantite, prochaine, score, motifs);
    }

    /** Id -> "Prénom Nom", one query for the whole list. */
    public Map<String, String> nomsUtilisateurs(Collection<String> ids) {
        Set<String> uniques = ids.stream().filter(Objects::nonNull).collect(Collectors.toSet());
        Map<String, String> noms = new HashMap<>();
        utilisateurRepository.findAllById(uniques).forEach(u -> noms.put(u.getId(),
                Stream.of(u.getPrenom(), u.getNom()).filter(Objects::nonNull).collect(Collectors.joining(" "))));
        return noms;
    }

    private Map<String, Verger> vergersParId(Collection<String> ids) {
        Set<String> uniques = ids.stream().filter(Objects::nonNull).collect(Collectors.toSet());
        Map<String, Verger> vergers = new HashMap<>();
        vergerRepository.findAllById(uniques).forEach(v -> vergers.put(v.getId(), v));
        return vergers;
    }

    private Map<String, Double> dernieresMaturites(Collection<String> vergerIds) {
        Map<String, Double> maturites = new HashMap<>();
        for (String vergerId : vergerIds) {
            mesureMaturiteRepository.findFirstByVergerIdOrderByDateMesureDesc(vergerId)
                    .ifPresent(m -> maturites.put(vergerId, m.getIndiceMaturite()));
        }
        return maturites;
    }
}
