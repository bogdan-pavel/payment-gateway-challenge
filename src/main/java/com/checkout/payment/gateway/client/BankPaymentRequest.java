package com.checkout.payment.gateway.client;

import com.checkout.payment.gateway.model.PaymentRequest;
import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * The request body the acquiring bank expects. Kept separate from the merchant-facing
 * PaymentRequest so a change in the bank's API does not change the merchant's API.
 */
public record BankPaymentRequest(
    @JsonProperty("card_number") String cardNumber,
    @JsonProperty("expiry_date") String expiryDate,
    String currency,
    int amount,
    String cvv) {

  public static BankPaymentRequest from(PaymentRequest request) {
    return new BankPaymentRequest(
        request.cardNumber(),
        String.format("%02d/%d", request.expiryMonth(), request.expiryYear()),
        request.currency(),
        request.amount(),
        request.cvv());
  }

  // Only the last four card digits are printed, even if this object is logged.
  // The CVV and expiry date are left out.
  @Override
  public String toString() {
    return "BankPaymentRequest{cardNumber=****" + lastFour(cardNumber)
        + ", currency=" + currency + ", amount=" + amount + "}";
  }

  private static String lastFour(String number) {
    return number == null || number.length() < 4 ? "" : number.substring(number.length() - 4);
  }
}
