package com.checkout.payment.gateway.model;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import java.time.YearMonth;

/** A merchant's request to process a card payment. */
public record PaymentRequest(

    @JsonProperty("card_number")
    @NotBlank(message = "card_number is required")
    @Pattern(regexp = "^\\d{14,19}$", message = "card_number must be 14-19 digits")
    String cardNumber,

    @JsonProperty("expiry_month")
    @NotNull(message = "expiry_month is required")
    @Min(value = 1, message = "expiry_month must be between 1 and 12")
    @Max(value = 12, message = "expiry_month must be between 1 and 12")
    Integer expiryMonth,

    @JsonProperty("expiry_year")
    @NotNull(message = "expiry_year is required")
    Integer expiryYear,

    @NotBlank(message = "currency is required")
    @Pattern(regexp = "^(GBP|USD|EUR)$", message = "currency must be one of GBP, USD or EUR")
    String currency,

    @NotNull(message = "amount is required")
    @Positive(message = "amount must be greater than 0")
    Integer amount,

    @NotBlank(message = "cvv is required")
    @Pattern(regexp = "^\\d{3,4}$", message = "cvv must be 3-4 digits")
    String cvv) {

  @JsonIgnore
  @AssertTrue(message = "expiry date must be in the future")
  public boolean isExpiryDateInTheFuture() {
    if (expiryMonth == null || expiryYear == null || expiryMonth < 1 || expiryMonth > 12) {
      return true;
    }
    return YearMonth.of(expiryYear, expiryMonth).isAfter(YearMonth.now());
  }

  // Never expose the full card number or the CVV in logs
  @Override
  public String toString() {
    return "PaymentRequest{" +
        "cardNumber=****" + lastFour(cardNumber) +
        ", expiryMonth=" + expiryMonth +
        ", expiryYear=" + expiryYear +
        ", currency='" + currency + '\'' +
        ", amount=" + amount +
        '}';
  }

  private static String lastFour(String number) {
    return number == null || number.length() < 4 ? "" : number.substring(number.length() - 4);
  }
}
