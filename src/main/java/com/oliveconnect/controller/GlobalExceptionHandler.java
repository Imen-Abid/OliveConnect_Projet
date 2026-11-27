package com.oliveconnect.controller;

import com.oliveconnect.controller.auth.IdentifiantsInvalidesException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.time.Instant;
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

    private ResponseEntity<Map<String, Object>> corps(HttpStatus statut, String message) {
        return ResponseEntity.status(statut).body(Map.of(
                "status", statut.value(),
                "error", statut.getReasonPhrase(),
                "message", message != null ? message : "",
                "timestamp", Instant.now().toString()
        ));
    }
}
