package com.oliveconnect.controller;

import com.oliveconnect.controller.auth.IdentifiantsInvalidesException;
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
 * Maps the exception vocabulary every Service has used since step 12/13 --
 * IllegalArgumentException for "not found", IllegalStateException for a
 * business-rule conflict, SecurityException for "not allowed" -- onto HTTP
 * status codes, in one place instead of scattered try/catch across
 * controllers. That vocabulary was chosen deliberately back then specifically
 * so this step wouldn't have to invent a mapping for a dozen different
 * custom exception types.
 *
 * Known trade-off, not a forgotten edge case: reusing plain JDK exceptions
 * this way means a genuine bug that happens to throw IllegalArgumentException
 * for an unrelated reason would also surface as a 404. A dedicated exception
 * hierarchy (e.g. RessourceIntrouvableException) would remove that ambiguity,
 * but retrofitting every throw site across five Service-layer steps is a
 * separate, larger refactor than this Security step -- flagged for later,
 * not done here under a different name.
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(IdentifiantsInvalidesException.class)
    public ResponseEntity<Map<String, Object>> identifiantsInvalides(IdentifiantsInvalidesException e) {
        return corps(HttpStatus.UNAUTHORIZED, e.getMessage());
    }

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
