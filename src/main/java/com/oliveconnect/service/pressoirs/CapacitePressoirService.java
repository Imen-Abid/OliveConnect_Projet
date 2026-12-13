package com.oliveconnect.service.pressoirs;

import com.oliveconnect.entity.enums.StatutPressoir;
import com.oliveconnect.entity.enums.StatutReception;
import com.oliveconnect.entity.enums.StatutTournee;
import com.oliveconnect.entity.planification.Tournee;
import com.oliveconnect.entity.pressoirs.Pressoir;
import com.oliveconnect.entity.pressoirs.Reception;
import com.oliveconnect.exception.RequeteInvalideException;
import com.oliveconnect.repository.planification.TourneeRepository;
import com.oliveconnect.repository.pressoirs.PressoirRepository;
import com.oliveconnect.repository.pressoirs.ReceptionRepository;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * RP08 "Communiquer la capacité disponible". capaciteTotale is the pressoir's
 * daily processing capacity; what is still available on a day is that capacity
 * minus what was already received that day and what the tournées heading to the
 * pressoir that day still announce.
 */
@Service
public class CapacitePressoirService {

    public static final int JOURS_MAX = 62;

    private final PressoirRepository pressoirRepository;
    private final TourneeRepository tourneeRepository;
    private final ReceptionRepository receptionRepository;

    public CapacitePressoirService(PressoirRepository pressoirRepository, TourneeRepository tourneeRepository,
                                   ReceptionRepository receptionRepository) {
        this.pressoirRepository = pressoirRepository;
        this.tourneeRepository = tourneeRepository;
        this.receptionRepository = receptionRepository;
    }

    /**
     * chargeRecue: net weight received that day. chargeAttendue: what the tournées
     * of that day that are not received yet announce (collected, or else estimated).
     */
    public record CapaciteJour(LocalDate date, double capacite, double chargeRecue, double chargeAttendue,
                               double disponible, int livraisonsAttendues, boolean ferme) {

        public double tauxOccupation() {
            return capacite <= 0 ? 0 : Math.round((chargeRecue + chargeAttendue) * 1000 / capacite) / 10.0;
        }
    }

    public record CapacitePressoir(Pressoir pressoir, CapaciteJour jour) {
    }

    public CapaciteJour capaciteAu(Pressoir pressoir, LocalDate date) {
        return previsions(pressoir, date, 1).get(0);
    }

    /** One entry per day from debut, jours days long. */
    public List<CapaciteJour> previsions(Pressoir pressoir, LocalDate debut, int jours) {
        if (jours < 1 || jours > JOURS_MAX) {
            throw new RequeteInvalideException("La période doit compter entre 1 et " + JOURS_MAX + " jours.");
        }
        LocalDate fin = debut.plusDays(jours - 1L);
        List<Tournee> tournees = tourneeRepository.findVersPressoirEntre(pressoir.getId(), debut, fin).stream()
                .filter(t -> t.getStatutTournee() != StatutTournee.ANNULEE)
                .toList();
        Map<String, Reception> receptionsDesTournees = receptionRepository
                .findByTourneeIdIn(tournees.stream().map(Tournee::getId).toList()).stream()
                .collect(Collectors.toMap(Reception::getTourneeId, Function.identity(), (a, b) -> a));
        List<Reception> receptions = receptionRepository.findDuPressoirEntre(pressoir.getId(),
                debut.atStartOfDay(), fin.plusDays(1).atStartOfDay());

        double capacite = pressoir.getCapaciteTotale() != null ? pressoir.getCapaciteTotale() : 0;
        boolean ferme = pressoir.getStatutPressoir() == StatutPressoir.INDISPONIBLE;
        List<CapaciteJour> resultat = new ArrayList<>();
        for (int i = 0; i < jours; i++) {
            LocalDate jour = debut.plusDays(i);
            double recue = receptions.stream()
                    .filter(r -> r.getDateReception() != null && r.getDateReception().toLocalDate().equals(jour))
                    .filter(CapacitePressoirService::compte)
                    .mapToDouble(r -> r.getPoidsNet() != null ? r.getPoidsNet() : 0)
                    .sum();
            double attendue = 0;
            int nombre = 0;
            for (Tournee t : tournees) {
                if (!jour.equals(t.getDatePrevue()) || receptionsDesTournees.containsKey(t.getId())) {
                    continue;
                }
                attendue += quantiteAnnoncee(t);
                nombre++;
            }
            double disponible = ferme ? 0 : Math.max(0, capacite - recue - attendue);
            resultat.add(new CapaciteJour(jour, capacite, recue, attendue, disponible, nombre, ferme));
        }
        return resultat;
    }

    /** Every pressoir with its capacity on that day, the most available first (RC planning a tournée). */
    public List<CapacitePressoir> capacitesAu(LocalDate date) {
        return pressoirRepository.findAll().stream()
                .map(p -> new CapacitePressoir(p, capaciteAu(p, date)))
                .sorted(Comparator.comparingDouble((CapacitePressoir c) -> -c.jour().disponible()))
                .toList();
    }

    /** Planned tournées still to deliver to this pressoir from that day on (RP09: who is impacted by a closure). */
    public List<Tournee> tourneesAVenir(String pressoirId, LocalDate depuis) {
        Set<String> recues = new HashSet<>();
        List<Tournee> tournees = tourneeRepository.findVersPressoirEntre(pressoirId, depuis, depuis.plusYears(1)).stream()
                .filter(t -> t.getStatutTournee() == StatutTournee.PLANIFIEE || t.getStatutTournee() == StatutTournee.EN_COURS)
                .toList();
        receptionRepository.findByTourneeIdIn(tournees.stream().map(Tournee::getId).toList())
                .forEach(r -> recues.add(r.getTourneeId()));
        return tournees.stream().filter(t -> !recues.contains(t.getId())).toList();
    }

    /** What a tournée announces: the collected quantity once known, else the estimate. */
    public static double quantiteAnnoncee(Tournee t) {
        Double q = t.getQuantiteTotale() != null ? t.getQuantiteTotale() : t.getQuantiteEstimee();
        return q != null ? q : 0;
    }

    private static boolean compte(Reception r) {
        return r.getStatutReception() == StatutReception.CONFIRMEE || r.getStatutReception() == StatutReception.TERMINEE;
    }
}
