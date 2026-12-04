package com.oliveconnect.exception;

import java.time.Duration;

/** Too many failed login attempts for this email: blocked for a while. Maps to 429 with a Retry-After header. */
public class TropDeTentativesException extends OliveConnectException {

    private final Duration attente;

    public TropDeTentativesException(Duration attente) {
        super("Trop de tentatives de connexion échouées. Réessayez dans "
                + Math.max(1, (attente.toSeconds() + 59) / 60) + " minute(s).");
        this.attente = attente;
    }

    public Duration getAttente() {
        return attente;
    }
}
