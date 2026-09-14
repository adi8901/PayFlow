package com.payflow.payment.exception;

public class ExcessRefundException extends RuntimeException {
    public ExcessRefundException(String message) {
        super(message);
    }
}
