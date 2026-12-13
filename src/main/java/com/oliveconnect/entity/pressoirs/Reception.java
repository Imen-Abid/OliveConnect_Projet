package com.oliveconnect.entity.pressoirs;

import com.oliveconnect.entity.enums.QualiteOlives;
import com.oliveconnect.entity.enums.StatutReception;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Version;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Document(collection = "receptions")
@Getter
@Setter
@NoArgsConstructor
public class Reception {

    @Id
    private String id;

    private LocalDateTime dateReception;

    /** Indexed: ReceptionRepository.findByStatutReception -- "en attente de confirmation" (RP03). */
    @Indexed
    private StatutReception statutReception;

    private Double quantiteRecue;

    private Double poidsBrut;

    private Double poidsNet;

    private Double indiceMaturite;

    private Double tauxOlivesAbimees;

    private Double tauxImpuretes;

    /** Diagram declares this "Observation" (capital O); normalised to standard Java field casing. */
    private String observation;

    private QualiteOlives qualiteGlobale;

    /** Why the delivery was refused (RP06), null otherwise. */
    private String motifRefus;

    /** Quantity the tournée announced when it was received (collected, or else estimated): RP10 compares it with poidsNet. */
    private Double quantiteAnnoncee;

    @Indexed
    private String pressoirId;

    /** At most one Reception per Tournee (diagram: Tournee "1" --> "0..1" Reception). */
    @Indexed(unique = true, sparse = true)
    private String tourneeId;

    /** Who personally confirmed it — kept even if the pressoir's responsable changes later. Indexed: ReceptionRepository.findByResponsablePressoirId. */
    @Indexed
    private String responsablePressoirId;

    /** Nullable: set when SystemePressoir (step 6) transmitted this reception automatically. */
    private String systemePressoirId;

    /** Embedded sub-documents, not a separate collection (see Pesee). */
    private List<Pesee> pesees = new ArrayList<>();

    /**
     * Added after a review: every other entity with a read-modify-write
     * method got @Version in the original fix round, but this one was
     * missed -- ajouterPesee() reads the pesees list, appends in memory,
     * recomputes totals, then saves, which is a real lost-update race if
     * two weighings of the same delivery happen close together.
     */
    @Version
    private Long version;
}
