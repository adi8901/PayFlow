package com.payflow.payment.service;

import com.payflow.payment.entity.Refund;

public interface RefundProcessor {
    boolean process(Refund refund);
}
