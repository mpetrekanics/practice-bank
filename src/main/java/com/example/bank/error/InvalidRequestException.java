package com.example.bank.error;

/** The request itself is invalid, independent of the current data. Mapped to 400. */
public class InvalidRequestException extends RuntimeException {

    public InvalidRequestException(String message) {
        super(message);
    }
}
