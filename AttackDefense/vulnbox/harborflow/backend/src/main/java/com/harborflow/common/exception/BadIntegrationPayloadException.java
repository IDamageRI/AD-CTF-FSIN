package com.harborflow.common.exception;

public class BadIntegrationPayloadException extends RuntimeException {
    public BadIntegrationPayloadException(String message, Throwable cause) {
        super(message, cause);
    }
}
