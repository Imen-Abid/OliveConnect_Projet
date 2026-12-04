package com.oliveconnect.service.utilisateurs;

import java.util.Locale;

/**
 * Email addresses are compared case-insensitively in practice: a person who
 * registered as "fatma@olive.tn" and logs in as "Fatma@olive.tn " is the same
 * person. Every service normalises an incoming email with this before storing
 * or looking it up, so the unique indexes on "email" also catch
 * case-only duplicates.
 */
public final class Emails {

    private Emails() {
    }

    public static String normaliser(String email) {
        return email == null ? null : email.trim().toLowerCase(Locale.ROOT);
    }
}
