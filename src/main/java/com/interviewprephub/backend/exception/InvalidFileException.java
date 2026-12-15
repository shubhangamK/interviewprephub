package com.interviewprephub.backend.exception;

/** Rejected upload; {@code unsupportedType} maps to 415, everything else to 400. */
public class InvalidFileException extends RuntimeException {

    private final boolean unsupportedType;

    public InvalidFileException(String message, boolean unsupportedType) {
        super(message);
        this.unsupportedType = unsupportedType;
    }

    public boolean isUnsupportedType() {
        return unsupportedType;
    }
}
