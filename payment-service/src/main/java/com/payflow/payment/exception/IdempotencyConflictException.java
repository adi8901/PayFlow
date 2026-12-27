package com.payflow.payment.exception;

import lombok.Getter;

@Getter
public class IdempotencyConflictException extends RuntimeException {

    private final String errorCode;

    public IdempotencyConflictException(String errorCode, String message) {
        super(message);
        this.errorCode = errorCode;
    }
}
