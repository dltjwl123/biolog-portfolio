package com.biolog.biologserver.identification.exception;

public class InaturalistException extends RuntimeException {
    public InaturalistException(String message) {
        super(message);
    }

    public InaturalistException(String message, Throwable cause) {
        super(message, cause);
    }
}
