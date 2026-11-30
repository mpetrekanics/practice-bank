package com.example.bank.error;

/** A requested resource does not exist. Mapped to 404. */
public class NotFoundException extends RuntimeException {

    public NotFoundException(String message) {
        super(message);
    }

    public static NotFoundException account(Long id) {
        return new NotFoundException("Account " + id + " not found");
    }
}
