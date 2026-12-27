package com.paymatch.ar;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Entry point for the PayMatch AR application.
 */
@SpringBootApplication
@EnableScheduling
public class PayMatchArApplication {

    public static void main(String[] args) {
        SpringApplication.run(PayMatchArApplication.class, args);
    }
}
