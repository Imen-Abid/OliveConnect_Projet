package com.oliveconnect;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * @EnableScheduling added in step 16: Spring ignores @Scheduled methods
 * (ImportScheduler) entirely unless this is present somewhere in the
 * context -- not an error, just silent inactivity, which is worse to debug
 * than a missing bean would be.
 */
@SpringBootApplication
@EnableScheduling
public class OliveConnectApplication {
    public static void main(String[] args) {
        SpringApplication.run(OliveConnectApplication.class, args);
    }
}
