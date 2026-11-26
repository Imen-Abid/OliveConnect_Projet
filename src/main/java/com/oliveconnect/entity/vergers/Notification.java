package com.oliveconnect.entity.vergers;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.LocalDateTime;

@Document(collection = "notifications")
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

    /** Recipient (Utilisateur#id) — every notification has exactly one. */
    @Indexed
    private String utilisateurId;

    /** Null when the notification wasn't triggered by an Alerte. */
    private String alerteId;
}
