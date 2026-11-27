package com.oliveconnect.controller.auth;

/**
 * Distinct from SecurityException (used throughout the Service layer for
 * ownership/authorization checks, mapped to 403) on purpose: a failed login
 * is "I don't know who you are" (401 Unauthorized), not "I know who you are
 * and you're not allowed" (403 Forbidden) -- collapsing the two into one
 * HTTP status would lose a distinction a real frontend needs (401 means
 * "show the login form again"; 403 doesn't).
 */
public class IdentifiantsInvalidesException extends RuntimeException {

    public IdentifiantsInvalidesException() {
        super("Email ou mot de passe incorrect, ou compte désactivé.");
    }
}
