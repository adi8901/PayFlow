package com.payflow.payment.service;

import com.payflow.payment.entity.Payment;

public interface PaymentProcessor {
    /**
     * Simulates processing a payment and returns whether it succeeded or failed.
     *
     * @param payment The payment to process.
     * @return true if processing was successful, false if it failed.
     */
    boolean process(Payment payment);
}
