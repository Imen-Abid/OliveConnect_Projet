package com.oliveconnect.security;

import com.oliveconnect.exception.TropDeTentativesException;
import com.oliveconnect.service.utilisateurs.Emails;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Brute-force protection for /api/auth/login: after ECHECS_MAX wrong
 * passwords for the same email within FENETRE, that email is blocked for
 * BLOCAGE -- even the right password is refused meanwhile, so guessing
 * thousands of passwords becomes impossible. A successful login resets the
 * counter.
 *
 * Counted per email (the thing being attacked), in memory: enough for the
 * single API instance this project runs. With several instances behind a
 * load balancer, this state would have to move to a shared store (Mongo
 * with a TTL index, Redis...).
 */
@Component
public class LimiteurTentativesConnexion {

    static final int ECHECS_MAX = 5;
    static final Duration FENETRE = Duration.ofMinutes(15);
    static final Duration BLOCAGE = Duration.ofMinutes(15);
    /** Above this many tracked emails, expired entries are purged so the map can't grow forever. */
    private static final int TAILLE_AVANT_NETTOYAGE = 10_000;

    private record Etat(int echecs, Instant debutFenetre, Instant bloqueJusqua) {
    }

    private final Map<String, Etat> etats = new ConcurrentHashMap<>();
    private final Clock horloge;

    public LimiteurTentativesConnexion() {
        this(Clock.systemUTC());
    }

    LimiteurTentativesConnexion(Clock horloge) {
        this.horloge = horloge;
    }

    /** Throws TropDeTentativesException (429) while this email is blocked. Call before checking the password. */
    public void verifierNonBloque(String email) {
        Etat etat = etats.get(cle(email));
        Instant maintenant = horloge.instant();
        if (etat != null && etat.bloqueJusqua() != null && maintenant.isBefore(etat.bloqueJusqua())) {
            throw new TropDeTentativesException(Duration.between(maintenant, etat.bloqueJusqua()));
        }
    }

    public void enregistrerEchec(String email) {
        Instant maintenant = horloge.instant();
        etats.compute(cle(email), (k, etat) -> {
            if (etat == null || maintenant.isAfter(etat.debutFenetre().plus(FENETRE))
                    || (etat.bloqueJusqua() != null && !maintenant.isBefore(etat.bloqueJusqua()))) {
                etat = new Etat(0, maintenant, null);
            }
            int echecs = etat.echecs() + 1;
            Instant bloqueJusqua = echecs >= ECHECS_MAX ? maintenant.plus(BLOCAGE) : null;
            return new Etat(echecs, etat.debutFenetre(), bloqueJusqua);
        });
        if (etats.size() > TAILLE_AVANT_NETTOYAGE) {
            nettoyer(maintenant);
        }
    }

    public void enregistrerSucces(String email) {
        etats.remove(cle(email));
    }

    private void nettoyer(Instant maintenant) {
        etats.entrySet().removeIf(e -> {
            Etat etat = e.getValue();
            boolean fenetreFinie = maintenant.isAfter(etat.debutFenetre().plus(FENETRE));
            boolean blocageFini = etat.bloqueJusqua() == null || maintenant.isAfter(etat.bloqueJusqua());
            return fenetreFinie && blocageFini;
        });
    }

    private static String cle(String email) {
        return Emails.normaliser(email == null ? "" : email);
    }
}
