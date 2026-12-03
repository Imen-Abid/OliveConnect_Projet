package com.oliveconnect.exception;

/**
 * Base type for every business-rule exception this project throws
 * deliberately -- as opposed to a genuine bug that happens to trip over a
 * plain JDK exception (IllegalArgumentException, IllegalStateException,
 * SecurityException) for an unrelated reason. Introduced after a review
 * flagged that reusing JDK exceptions as a signaling vocabulary (steps
 * 12-13) meant the two couldn't be told apart by GlobalExceptionHandler.
 * The JDK-exception handlers stay in place too, as a fallback for anything
 * unexpected -- these new types are what every Service now throws on
 * purpose, unambiguously.
 */
public abstract class OliveConnectException extends RuntimeException {

    protected OliveConnectException(String message) {
        super(message);
    }
}
