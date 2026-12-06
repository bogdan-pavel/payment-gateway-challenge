package com.checkout.payment.gateway.model;

import com.checkout.payment.gateway.enums.PaymentStatus;
import java.util.List;

/**
 * Returned with 400 Bad Request when a payment request fails validation.
 * The request never reaches the acquiring bank and is not stored.
 */
public record RejectedPaymentResponse(PaymentStatus status, List<String> errors) {

  public RejectedPaymentResponse(List<String> errors) {
    this(PaymentStatus.REJECTED, List.copyOf(errors));
  }
}
