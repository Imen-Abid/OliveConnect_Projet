package com.oliveconnect.controller;

import com.oliveconnect.controller.auth.IdentifiantsInvalidesException;
import com.oliveconnect.exception.AccesRefuseException;
import com.oliveconnect.exception.ConflitMetierException;
import com.oliveconnect.exception.RequeteInvalideException;
import com.oliveconnect.exception.RessourceIntrouvableException;
import com.oliveconnect.exception.TropDeTentativesException;
import org.springframework.http.HttpHeaders;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Maps exceptions onto HTTP status codes in one place instead of scattered
 * try/catch across controllers.
 *
 * Primary vocabulary (added after a review): the com.oliveconnect.exception
 * hierarchy -- RessourceIntrouvableException (404), ConflitMetierException
 * (409), AccesRefuseException (403), RequeteInvalideException (400) -- which
 * every Service now throws deliberately and unambiguously. This replaces the
 * original step-12/13 approach of reusing plain JDK exceptions
 * (IllegalArgumentException/IllegalStateException/SecurityException) for the
 * same purpose, which worked but meant a genuine bug that happened to throw
 * one of those for an unrelated reason would be indistinguishable from an
 * intentional signal.
 *
 * The JDK exception handlers below are kept anyway, as a fallback safety net
 * for anything unexpected (framework code, a real bug) -- not because any
 * Service still throws them on purpose.
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(IdentifiantsInvalidesException.class)
    public ResponseEntity<Map<String, Object>> identifiantsInvalides(IdentifiantsInvalidesException e) {
        return corps(HttpStatus.UNAUTHORIZED, e.getMessage());
    }

    @ExceptionHandler(RessourceIntrouvableException.class)
    public ResponseEntity<Map<String, Object>> ressourceIntrouvable(RessourceIntrouvableException e) {
        return corps(HttpStatus.NOT_FOUND, e.getMessage());
    }

    @ExceptionHandler(ConflitMetierException.class)
    public ResponseEntity<Map<String, Object>> conflitMetier(ConflitMetierException e) {
        return corps(HttpStatus.CONFLICT, e.getMessage());
    }

    @ExceptionHandler(AccesRefuseException.class)
    public ResponseEntity<Map<String, Object>> accesRefuse(AccesRefuseException e) {
        return corps(HttpStatus.FORBIDDEN, e.getMessage());
    }

    @ExceptionHandler(RequeteInvalideException.class)
    public ResponseEntity<Map<String, Object>> requeteInvalide(RequeteInvalideException e) {
        return corps(HttpStatus.BAD_REQUEST, e.getMessage());
    }

    /**
     * A unique index refused the write (same immatriculation, same email...)
     * -- the database's last line of defence when a Service didn't check
     * first, or two requests raced. A conflict (409), not a server error (500).
     */
    @ExceptionHandler(DuplicateKeyException.class)
    public ResponseEntity<Map<String, Object>> doublon(DuplicateKeyException e) {
        return corps(HttpStatus.CONFLICT, "Cette valeur existe déjà (doublon refusé par la base de données).");
    }

    @ExceptionHandler(TropDeTentativesException.class)
    public ResponseEntity<Map<String, Object>> tropDeTentatives(TropDeTentativesException e) {
        ResponseEntity<Map<String, Object>> reponse = corps(HttpStatus.TOO_MANY_REQUESTS, e.getMessage());
        return ResponseEntity.status(reponse.getStatusCode())
                .header(HttpHeaders.RETRY_AFTER, String.valueOf(Math.max(1, e.getAttente().toSeconds())))
                .body(reponse.getBody());
    }

    /** Fallback only -- see class comment. Nothing in this project throws these on purpose anymore. */
    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, Object>> introuvable(IllegalArgumentException e) {
        return corps(HttpStatus.NOT_FOUND, e.getMessage());
    }

    @ExceptionHandler(IllegalStateException.class)
    public ResponseEntity<Map<String, Object>> conflit(IllegalStateException e) {
        return corps(HttpStatus.CONFLICT, e.getMessage());
    }

    @ExceptionHandler(SecurityException.class)
    public ResponseEntity<Map<String, Object>> interdit(SecurityException e) {
        return corps(HttpStatus.FORBIDDEN, e.getMessage());
    }

    /**
     * Added after a review: every @Version field in this project exists
     * specifically to make this exception possible (step 14's
     * affecter()/liberer(), Reception.ajouterPesee, etc.), but until now
     * nothing mapped it -- a genuine concurrent conflict (two
     * ResponsableLogistique double-booking the same tracteur at the same
     * instant) surfaced as a raw, unhandled 500 instead of a clean,
     * actionable 409.
     */
    @ExceptionHandler(OptimisticLockingFailureException.class)
    public ResponseEntity<Map<String, Object>> conflitDeVersion(OptimisticLockingFailureException e) {
        return corps(HttpStatus.CONFLICT, "Cette ressource a été modifiée entre-temps par quelqu'un d'autre. Veuillez recharger et réessayer.");
    }

    /**
     * Added after a review: @Valid on a request body (ConnexionDemande's
     * @NotBlank fields, and whatever DTOs the future Controller layer adds)
     * throws this when validation fails. Without a handler, Spring's own
     * default would still return 400, but as a generic error body with no
     * indication of which field was the problem -- this reports each one.
     */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<Map<String, Object>> validationEchouee(MethodArgumentNotValidException e) {
        Map<String, String> erreursParChamp = new LinkedHashMap<>();
        for (FieldError erreur : e.getBindingResult().getFieldErrors()) {
            erreursParChamp.put(erreur.getField(), erreur.getDefaultMessage());
        }
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(Map.of(
                "status", HttpStatus.BAD_REQUEST.value(),
                "error", HttpStatus.BAD_REQUEST.getReasonPhrase(),
                "champs", erreursParChamp,
                "timestamp", Instant.now().toString()
        ));
    }

    private ResponseEntity<Map<String, Object>> corps(HttpStatus statut, String message) {
        return ResponseEntity.status(statut).body(Map.of(
                "status", statut.value(),
                "error", statut.getReasonPhrase(),
                "message", message != null ? message : "",
                "timestamp", Instant.now().toString()
        ));
    }
}
