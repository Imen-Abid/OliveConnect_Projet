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
import java.util.ArrayList;
import java.util.List;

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

    /** ChefEquipe directing this tournee (diagram: ChefEquipe "1" --> "0..*" Tournee : dirige). */
    @Indexed
    private String chefEquipeId;

    /**
     * Denormalised list of DemandeRecolte ids grouped in this tournee, so the
     * UI can show "what's in this tournee" without a cross-collection query.
     * Each DemandeRecolte also keeps its own tourneeId for the reverse lookup.
     */
    private List<String> demandeIds = new ArrayList<>();

    /** Optimistic lock: protects demandeIds and statutTournee from concurrent writers. */
    @Version
    private Long version;
}
