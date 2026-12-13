package com.oliveconnect.service.pressoirs;

import com.oliveconnect.entity.enums.StatutCollecte;
import com.oliveconnect.entity.enums.StatutTournee;
import com.oliveconnect.entity.planification.SuiviCollecte;
import com.oliveconnect.entity.planification.Tournee;
import com.oliveconnect.entity.pressoirs.Pesee;
import com.oliveconnect.entity.pressoirs.Pressoir;
import com.oliveconnect.entity.pressoirs.Reception;
import com.oliveconnect.entity.utilisateurs.Utilisateur;
import com.oliveconnect.entity.vergers.DemandeRecolte;
import com.oliveconnect.entity.vergers.Verger;
import com.oliveconnect.exception.RequeteInvalideException;
import com.oliveconnect.repository.planification.TourneeRepository;
import com.oliveconnect.repository.pressoirs.ReceptionRepository;
import com.oliveconnect.repository.utilisateurs.UtilisateurRepository;
import com.oliveconnect.repository.vergers.DemandeRecolteRepository;
import com.oliveconnect.repository.vergers.VergerRepository;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * RP02 "Consulter les livraisons prévues", RP04 "Identifier une livraison" and
 * RP07 "Consulter l'historique": a tournée seen from the pressoir, with its
 * vergers, their owners and what each one brought.
 */
@Service
public class LivraisonService {

    private static final List<StatutTournee> EN_ROUTE =
            List.of(StatutTournee.PLANIFIEE, StatutTournee.EN_COURS, StatutTournee.TERMINEE);

    private final TourneeRepository tourneeRepository;
    private final ReceptionRepository receptionRepository;
    private final DemandeRecolteRepository demandeRecolteRepository;
    private final VergerRepository vergerRepository;
    private final UtilisateurRepository utilisateurRepository;

    public LivraisonService(TourneeRepository tourneeRepository, ReceptionRepository receptionRepository,
                            DemandeRecolteRepository demandeRecolteRepository, VergerRepository vergerRepository,
                            UtilisateurRepository utilisateurRepository) {
        this.tourneeRepository = tourneeRepository;
        this.receptionRepository = receptionRepository;
        this.demandeRecolteRepository = demandeRecolteRepository;
        this.vergerRepository = vergerRepository;
        this.utilisateurRepository = utilisateurRepository;
    }

    /** poidsNet: what the pressoir weighed for this verger (sum of its pesées), null if not weighed separately. */
    public record CollecteLivree(String demandeId, String vergerId, String vergerNom, String agriculteurId,
                                 String agriculteurNom, Double quantiteEstimee, Double quantiteRecoltee,
                                 StatutCollecte statut, Double poidsNet) {
    }

    /** sansPressoir: an old tournée planned without destination, which any pressoir may receive. */
    public record Livraison(Tournee tournee, String chefEquipeNom, List<CollecteLivree> collectes,
                            Reception reception, boolean sansPressoir) {

        public boolean receptionnable() {
            return reception == null && (tournee.getStatutTournee() == StatutTournee.EN_COURS
                    || tournee.getStatutTournee() == StatutTournee.TERMINEE);
        }
    }

    /**
     * RP02: the tournées heading to this pressoir and not received yet, the ones that
     * can be received now first, then by date.
     */
    public List<Livraison> livraisonsAttendues(Pressoir pressoir) {
        List<Tournee> tournees = new ArrayList<>(tourneeRepository.findByPressoirIdAndStatutTourneeIn(pressoir.getId(), EN_ROUTE));
        tournees.addAll(tourneeRepository.findByPressoirIdIsNullAndStatutTournee(StatutTournee.TERMINEE));
        Set<String> recues = receptionRepository.findByTourneeIdIn(tournees.stream().map(Tournee::getId).toList()).stream()
                .map(Reception::getTourneeId).collect(Collectors.toSet());
        List<Tournee> attendues = tournees.stream().filter(t -> !recues.contains(t.getId())).toList();
        return construire(attendues, Map.of()).stream()
                .sorted(Comparator.comparing((Livraison l) -> !l.receptionnable())
                        .thenComparing(l -> l.tournee().getDatePrevue(), Comparator.nullsLast(Comparator.naturalOrder())))
                .toList();
    }

    /** RP07: receptions of this pressoir, latest first, optionally limited to a period (dates included). */
    public List<Livraison> historique(Pressoir pressoir, LocalDate debut, LocalDate fin) {
        List<Reception> receptions;
        if (debut == null && fin == null) {
            receptions = receptionRepository.findByPressoirId(pressoir.getId());
        } else {
            LocalDate de = debut != null ? debut : LocalDate.of(2000, 1, 1);
            LocalDate a = fin != null ? fin : LocalDate.now().plusYears(1);
            if (a.isBefore(de)) {
                throw new RequeteInvalideException("La date de fin doit suivre la date de début.");
            }
            receptions = receptionRepository.findDuPressoirEntre(pressoir.getId(), de.atStartOfDay(), a.plusDays(1).atStartOfDay());
        }
        Map<String, Reception> parTournee = receptions.stream()
                .filter(r -> r.getTourneeId() != null)
                .collect(Collectors.toMap(Reception::getTourneeId, Function.identity(), (x, y) -> x));
        Map<String, Tournee> tournees = tourneeRepository.findAllById(parTournee.keySet()).stream()
                .collect(Collectors.toMap(Tournee::getId, Function.identity()));
        Map<String, Livraison> livraisons = construire(tournees.values(), parTournee).stream()
                .collect(Collectors.toMap(l -> l.tournee().getId(), Function.identity()));
        return receptions.stream()
                .sorted(Comparator.comparing(Reception::getDateReception, Comparator.nullsLast(Comparator.reverseOrder())))
                .map(r -> {
                    Livraison l = r.getTourneeId() != null ? livraisons.get(r.getTourneeId()) : null;
                    return l != null ? l : new Livraison(null, null, List.of(), r, false);
                })
                .toList();
    }

    public Livraison pour(Tournee tournee, Reception reception) {
        Map<String, Reception> receptions = reception != null ? Map.of(tournee.getId(), reception) : Map.of();
        return construire(List.of(tournee), receptions).get(0);
    }

    private List<Livraison> construire(Collection<Tournee> tournees, Map<String, Reception> receptions) {
        Set<String> demandeIds = new HashSet<>();
        tournees.forEach(t -> {
            demandeIds.addAll(t.getDemandeIds());
            t.getSuivis().forEach(s -> demandeIds.add(s.getDemandeId()));
        });
        Map<String, DemandeRecolte> demandes = demandeRecolteRepository.findAllById(demandeIds).stream()
                .collect(Collectors.toMap(DemandeRecolte::getId, Function.identity()));
        Map<String, Verger> vergers = vergerRepository.findAllById(
                        demandes.values().stream().map(DemandeRecolte::getVergerId).filter(Objects::nonNull).distinct().toList())
                .stream().collect(Collectors.toMap(Verger::getId, Function.identity()));
        Set<String> personnes = new HashSet<>();
        vergers.values().forEach(v -> personnes.add(v.getAgriculteurId()));
        demandes.values().forEach(d -> personnes.add(d.getAgriculteurId()));
        tournees.forEach(t -> personnes.add(t.getChefEquipeId()));
        personnes.remove(null);
        Map<String, Utilisateur> utilisateurs = utilisateurRepository.findAllById(personnes).stream()
                .collect(Collectors.toMap(Utilisateur::getId, Function.identity()));

        List<Livraison> resultat = new ArrayList<>();
        for (Tournee t : tournees) {
            Reception reception = receptions.get(t.getId());
            List<String> ids = new ArrayList<>(t.getDemandeIds());
            t.getSuivis().forEach(s -> {
                if (!ids.contains(s.getDemandeId())) {
                    ids.add(s.getDemandeId());
                }
            });
            List<CollecteLivree> collectes = ids.stream().map(id -> {
                DemandeRecolte d = demandes.get(id);
                Verger v = d != null ? vergers.get(d.getVergerId()) : null;
                String agriId = v != null && v.getAgriculteurId() != null ? v.getAgriculteurId() : d != null ? d.getAgriculteurId() : null;
                SuiviCollecte suivi = t.suiviDe(id).orElse(null);
                return new CollecteLivree(id, d != null ? d.getVergerId() : null, v != null ? v.getNom() : "Verger inconnu",
                        agriId, nom(utilisateurs.get(agriId)), d != null ? d.getQuantiteEstimee() : null,
                        suivi != null ? suivi.getQuantiteRecoltee() : null,
                        suivi != null ? suivi.getStatut() : StatutCollecte.A_FAIRE, poidsDe(reception, id));
            }).toList();
            resultat.add(new Livraison(t, nom(utilisateurs.get(t.getChefEquipeId())), collectes, reception,
                    t.getPressoirId() == null));
        }
        return resultat;
    }

    private static Double poidsDe(Reception reception, String demandeId) {
        if (reception == null) {
            return null;
        }
        List<Pesee> pesees = reception.getPesees().stream().filter(p -> demandeId.equals(p.getDemandeId())).toList();
        return pesees.isEmpty() ? null : pesees.stream().mapToDouble(p -> p.getPoidsNet() != null ? p.getPoidsNet() : 0).sum();
    }

    static String nom(Utilisateur u) {
        if (u == null) {
            return null;
        }
        return ((u.getPrenom() != null ? u.getPrenom() + " " : "") + (u.getNom() != null ? u.getNom() : "")).trim();
    }
}
