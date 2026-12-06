package com.checkout.payment.gateway.exception;

/** The acquiring bank could not give an answer, so the payment has no outcome. */
public class BankUnavailableException extends RuntimeException {

  public BankUnavailableException(String message, Throwable cause) {
    super(message, cause);
  }
}
