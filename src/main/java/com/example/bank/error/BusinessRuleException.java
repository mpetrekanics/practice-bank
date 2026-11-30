package com.example.bank.error;

/** The request is well-formed but violates a business rule given the current data. Mapped to 422. */
public class BusinessRuleException extends RuntimeException {

    public BusinessRuleException(String message) {
        super(message);
    }
}
