package com.oliveconnect.entity.vergers;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.index.CompoundIndexes;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.LocalDateTime;

/**
 * Two compound indexes instead of a single-field one on utilisateurId: every
 * real query here filters by utilisateurId AND something else (unread-only,
 * or newest-first), and MongoDB can only use one index per query. A compound
 * index whose first field is utilisateurId still serves plain
 * "utilisateurId = ?" lookups too (index prefixing), so nothing is lost by
 * dropping the single-field @Indexed that was here before.
 */
@Document(collection = "notifications")
@CompoundIndexes({
        @CompoundIndex(name = "utilisateur_lu_idx", def = "{'utilisateurId': 1, 'lu': 1}"),
        @CompoundIndex(name = "utilisateur_dateEnvoi_idx", def = "{'utilisateurId': 1, 'dateEnvoi': -1}")
})
@Getter
@Setter
@NoArgsConstructor
public class Notification {

    @Id
    private String id;

    private String titre;

    private String message;

    private LocalDateTime dateEnvoi;

    private Boolean lu;

    /** Recipient (Utilisateur#id) — every notification has exactly one. Covered by the compound indexes above. */
    private String utilisateurId;

    /** Null when the notification wasn't triggered by an Alerte. */
    private String alerteId;
}
