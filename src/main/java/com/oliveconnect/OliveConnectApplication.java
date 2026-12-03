package com.oliveconnect;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.security.servlet.UserDetailsServiceAutoConfiguration;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * @EnableScheduling added in step 16: Spring ignores @Scheduled methods
 * (ImportScheduler) entirely unless this is present somewhere in the
 * context -- not an error, just silent inactivity, which is worse to debug
 * than a missing bean would be.
 *
 * UserDetailsServiceAutoConfiguration excluded in step 17: this app never
 * defines a UserDetailsService bean (JwtAuthenticationFilter builds the
 * Authentication straight from a token's claims instead -- see the security
 * package), so without this exclusion Spring Boot falls back to an inert
 * in-memory user with a random generated password, logged as a warning on
 * every startup for an account nothing in this app ever authenticates
 * against. Harmless, but confusing noise worth turning off rather than
 * leaving unexplained in the logs.
 */
@SpringBootApplication(exclude = UserDetailsServiceAutoConfiguration.class)
@EnableScheduling
public class OliveConnectApplication {
    public static void main(String[] args) {
        SpringApplication.run(OliveConnectApplication.class, args);
    }
}
