package com.oliveconnect.exception;

/** "X introuvable" -- replaces IllegalArgumentException used for this purpose since step 12. Maps to 404. */
public class RessourceIntrouvableException extends OliveConnectException {

    public RessourceIntrouvableException(String message) {
        super(message);
    }
}
