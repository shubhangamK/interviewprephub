package com.interviewprephub.backend.exception;

/** Thrown when an entity does not exist or does not belong to the current user (never leaks which). */
public class ResourceNotFoundException extends RuntimeException {
    public ResourceNotFoundException(String message) {
        super(message);
    }
}
