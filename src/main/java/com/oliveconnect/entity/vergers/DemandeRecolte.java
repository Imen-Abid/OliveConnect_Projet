package com.oliveconnect.entity.vergers;

import com.oliveconnect.entity.enums.StatutDemande;
import com.oliveconnect.entity.enums.TypeRecolte;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Version;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.LocalDate;

@Document(collection = "demandes_recolte")
@Getter
@Setter
@NoArgsConstructor
public class DemandeRecolte {

    @Id
    private String id;

    private LocalDate dateDemande;

    private LocalDate dateSouhaitee;

    private Double quantiteEstimee;

    private TypeRecolte typeRecolte;

    /** Indexed: DemandeRecolteRepository.findByStatutRecolte backs RC02 "Consulter les demandes". */
    @Indexed
    private StatutDemande statutRecolte;

    private String commentaire;

    /** Verger concerned by this request (diagram: DemandeRecolte "0..*" --> "1" Verger). */
    @Indexed
    private String vergerId;

    /** Agriculteur who filed the request. */
    @Indexed
    private String agriculteurId;

    /** Set once a ResponsableCollecte looks at it; null while EN_ATTENTE. */
    private String responsableCollecteId;

    /** Set once grouped into a Tournee (entity added in step 4); null until then. Indexed: DemandeRecolteRepository.findByTourneeId. */
    @Indexed
    private String tourneeId;

    /**
     * Optimistic lock: not in the original list of 4, added for the same
     * reason — an Agriculteur cancelling (A10.3) at the exact moment a
     * ResponsableCollecte validates it (RC04) is the same race, just between
     * a different pair of actors.
     */
    @Version
    private Long version;
}
