package com.oliveconnect.security;

import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HexFormat;

/**
 * Generates the secrets sent by email (6-digit verification codes, invitation
 * tokens) and hashes invitation tokens before they are stored.
 *
 * Only hashes are ever persisted: someone who can read the database (a dump,
 * a backup) still cannot verify an email or activate an account with what
 * they find there.
 *
 * - Verification codes are hashed with the BCrypt PasswordEncoder (salted)
 *   by the caller: a 6-digit code has only 1,000,000 values, so a fast
 *   unsalted hash would be trivially reversible.
 * - Invitation tokens are 256-bit random values: SHA-256 is enough, and being
 *   deterministic it lets us look the account up directly by the hash.
 */
@Component
public class JetonsSecurite {

    private final SecureRandom random = new SecureRandom();

    /** "000000".."999999", leading zeros kept. */
    public String genererCodeASixChiffres() {
        return String.format("%06d", random.nextInt(1_000_000));
    }

    /** 32 random bytes, URL-safe Base64 without padding (43 characters) -- safe to put in a link. */
    public String genererJeton() {
        byte[] octets = new byte[32];
        random.nextBytes(octets);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(octets);
    }

    public String hacherJeton(String jeton) {
        try {
            MessageDigest sha256 = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(sha256.digest(jeton.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            // SHA-256 is mandatory on every Java platform.
            throw new IllegalStateException(e);
        }
    }
}
