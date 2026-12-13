package com.oliveconnect.entity.planification;

import com.oliveconnect.entity.enums.StatutTournee;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Version;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Document(collection = "tournees")
@Getter
@Setter
@NoArgsConstructor
public class Tournee {

    @Id
    private String id;

    /** Indexed: TourneeRepository.findByDatePrevue backs RL06 "Consulter le calendrier des tournées". */
    @Indexed
    private LocalDate datePrevue;

    /** Indexed: TourneeRepository.findByStatutTournee backs RC13 "Consulter l'avancement". */
    @Indexed
    private StatutTournee statutTournee;

    private Double quantiteTotale;

    /**
     * The planned quantity (sum of the grouped demandes' estimates), kept as is
     * once quantiteTotale becomes the quantity actually collected (CE07): RC14
     * "Consulter les performances" compares the two. Null on tournées created
     * before this field existed.
     */
    private Double quantiteEstimee;

    /** When the chef d'équipe started it (CE05): RC14 delays. Null until started. */
    private LocalDateTime dateDemarrage;

    /** When the chef d'équipe closed it (CE10): RC14 durations. Null until closed. */
    private LocalDateTime dateCloture;

    /** ChefEquipe directing this tournee (diagram: ChefEquipe "1" --> "0..*" Tournee : dirige). */
    @Indexed
    private String chefEquipeId;

    /**
     * RP02: the pressoir the olives are delivered to, chosen by the responsable
     * collecte when planning. Null on tournées planned before it existed: any
     * pressoir may then receive them once they are finished.
     */
    @Indexed
    private String pressoirId;

    /**
     * Denormalised list of DemandeRecolte ids grouped in this tournee, so the
     * UI can show "what's in this tournee" without a cross-collection query.
     * Each DemandeRecolte also keeps its own tourneeId for the reverse lookup.
     */
    private List<String> demandeIds = new ArrayList<>();

    /**
     * CE06/CE08: progress verger by verger, one entry per demande. Created when
     * the tournée starts (see synchroniserSuivis), absent on older tournées.
     */
    private List<SuiviCollecte> suivis = new ArrayList<>();

    /** CE06: what happened during the tournée, oldest first. */
    private List<PointAvancement> journal = new ArrayList<>();

    /** Optimistic lock: protects demandeIds and statutTournee from concurrent writers. */
    @Version
    private Long version;

    /**
     * One SuiviCollecte per demande of the tournée, in the tournée's order:
     * missing ones are created (A_FAIRE), ones whose demande left the tournée
     * are dropped. Also repairs older documents where the list is null.
     */
    public List<SuiviCollecte> synchroniserSuivis() {
        List<SuiviCollecte> actuels = suivis != null ? suivis : new ArrayList<>();
        Map<String, SuiviCollecte> parDemande = new LinkedHashMap<>();
        actuels.forEach(s -> parDemande.putIfAbsent(s.getDemandeId(), s));
        List<SuiviCollecte> resultat = new ArrayList<>();
        for (String demandeId : demandeIds != null ? demandeIds : List.<String>of()) {
            resultat.add(parDemande.getOrDefault(demandeId, new SuiviCollecte(demandeId)));
        }
        suivis = resultat;
        return suivis;
    }

    /** The demande's progress entry; empty if the demande is not in this tournée. */
    public Optional<SuiviCollecte> suiviDe(String demandeId) {
        return synchroniserSuivis().stream().filter(s -> s.getDemandeId().equals(demandeId)).findFirst();
    }

    public void noter(String message, boolean automatique) {
        if (journal == null) {
            journal = new ArrayList<>();
        }
        journal.add(new PointAvancement(LocalDateTime.now(), message, automatique));
    }
}
