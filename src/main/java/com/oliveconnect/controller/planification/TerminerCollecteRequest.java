package com.oliveconnect.controller.planification;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

/** CE07: the quantity collected on one verger, and an optional remark. */
public record TerminerCollecteRequest(@NotNull @PositiveOrZero Double quantiteRecoltee, @Size(max = 500) String commentaire) {
}
