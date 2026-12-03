package com.oliveconnect.exception;

/**
 * Added while retrofitting ImportService: its conformity checks (AD06.2 --
 * temperature/humidity/maturity index out of plausible range) aren't a
 * "not found" in any sense, so RessourceIntrouvableException would have been
 * a semantic mismatch even though the old blanket IllegalArgumentException
 * mapping would have let it slide as 404. This is a genuinely distinct
 * category: the caller's input is itself malformed/implausible. Maps to 400,
 * same status Bean Validation failures get (see GlobalExceptionHandler's
 * MethodArgumentNotValidException handler) -- complementary to that one,
 * which only covers annotation-based DTO validation at the controller
 * boundary, not service-layer business-data conformity checks like these.
 */
public class RequeteInvalideException extends OliveConnectException {

    public RequeteInvalideException(String message) {
        super(message);
    }
}
