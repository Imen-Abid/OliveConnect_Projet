package com.oliveconnect.controller.planification;

import jakarta.validation.constraints.Size;

/** RC15: why the tournée is cancelled -- optional, passed on to everyone notified. */
public record AnnulerTourneeRequest(@Size(max = 500) String motif) {
}
