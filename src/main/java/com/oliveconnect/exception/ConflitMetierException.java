package com.oliveconnect.exception;

/** A business-rule conflict ("déjà traitée", "email déjà utilisé", bad state transition...) -- replaces IllegalStateException used for this purpose since step 12. Maps to 409. */
public class ConflitMetierException extends OliveConnectException {

    public ConflitMetierException(String message) {
        super(message);
    }
}
