package com.oliveconnect.entity.planification;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * One line of a tournée's journal (CE06): either written by the chef d'équipe
 * (automatique = false, also sent to the responsables collecte) or recorded by
 * the application when something happens (start, a verger finished, closing).
 */
@Getter
@Setter
@NoArgsConstructor
public class PointAvancement {

    private LocalDateTime date;

    private String message;

    private boolean automatique;

    public PointAvancement(LocalDateTime date, String message, boolean automatique) {
        this.date = date;
        this.message = message;
        this.automatique = automatique;
    }
}
