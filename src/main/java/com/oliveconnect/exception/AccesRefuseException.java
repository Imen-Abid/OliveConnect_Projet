package com.oliveconnect.exception;

/** An ownership/authorization violation ("ce verger n'appartient pas à cet agriculteur"...) -- replaces SecurityException used for this purpose since step 13. Maps to 403. */
public class AccesRefuseException extends OliveConnectException {

    public AccesRefuseException(String message) {
        super(message);
    }
}
