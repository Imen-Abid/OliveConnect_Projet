package com.oliveconnect.entity.pressoirs;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * Embedded sub-document only — diagram models this as a composition
 * (Reception "1" *-- "0..*" Pesee), so it lives inside Reception#pesees
 * and has no "pesees" collection or @Document/@Id of its own.
 */
@Getter
@Setter
@NoArgsConstructor
public class Pesee {

    private String id;

    private Double poidsBrut;

    private Double poidsNet;

    private LocalDateTime datePesee;

    /** RP04: the demande (verger) this weighing belongs to; null for a weighing of the whole benne. */
    private String demandeId;

    /** Nullable: set when transmitted automatically by SystemePressoir (step 6). */
    private String sourceSystemeId;
}
