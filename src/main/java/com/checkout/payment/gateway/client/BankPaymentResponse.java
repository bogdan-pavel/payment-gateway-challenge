package com.checkout.payment.gateway.client;

import com.fasterxml.jackson.annotation.JsonProperty;

/** The acquiring bank's answer to a payment request. */
public record BankPaymentResponse(
    boolean authorized,
    @JsonProperty("authorization_code") String authorizationCode) {
}
