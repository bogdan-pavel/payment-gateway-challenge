package com.checkout.payment.gateway.model;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import java.time.YearMonth;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

class PaymentRequestValidationTest {

  private static final int NEXT_YEAR = YearMonth.now().getYear() + 1;

  private static Validator validator;

  @BeforeAll
  static void setUp() {
    validator = Validation.buildDefaultValidatorFactory().getValidator();
  }

  @Test
  void validRequestHasNoErrors() {
    assertThat(errors(validRequest())).isEmpty();
  }

  @ParameterizedTest
  @ValueSource(strings = {"12345678901234", "1234567890123456789"})
  void cardNumberOf14And19DigitsIsValid(String cardNumber) {
    PaymentRequest request = new PaymentRequest(cardNumber, 12, NEXT_YEAR, "GBP", 1050, "123");
    assertThat(errors(request)).isEmpty();
  }

  @Test
  void cvvWithLeadingZeroIsValid() {
    PaymentRequest request = new PaymentRequest("4111111111111111", 12, NEXT_YEAR, "GBP", 1050, "012");
    assertThat(errors(request)).isEmpty();
  }

  @ParameterizedTest(name = "{0}")
  @MethodSource("invalidRequests")
  void invalidRequestIsRejectedWithOneClearError(String description, PaymentRequest request,
      String expectedError) {
    assertThat(errors(request)).containsExactly(expectedError);
  }

  static Stream<Arguments> invalidRequests() {
    String card = "4111111111111111";
    YearMonth lastMonth = YearMonth.now().minusMonths(1);
    YearMonth thisMonth = YearMonth.now();
    return Stream.of(
        Arguments.of("missing card number",
            new PaymentRequest(null, 12, NEXT_YEAR, "GBP", 1050, "123"), "card_number is required"),
        Arguments.of("card number too short (13 digits)",
            new PaymentRequest("1234567890123", 12, NEXT_YEAR, "GBP", 1050, "123"),
            "card_number must be 14-19 digits"),
        Arguments.of("card number too long (20 digits)",
            new PaymentRequest("12345678901234567890", 12, NEXT_YEAR, "GBP", 1050, "123"),
            "card_number must be 14-19 digits"),
        Arguments.of("card number with letters",
            new PaymentRequest("4111abcd11111111", 12, NEXT_YEAR, "GBP", 1050, "123"),
            "card_number must be 14-19 digits"),
        Arguments.of("missing expiry month",
            new PaymentRequest(card, null, NEXT_YEAR, "GBP", 1050, "123"), "expiry_month is required"),
        Arguments.of("expiry month 0",
            new PaymentRequest(card, 0, NEXT_YEAR, "GBP", 1050, "123"),
            "expiry_month must be between 1 and 12"),
        Arguments.of("expiry month 13",
            new PaymentRequest(card, 13, NEXT_YEAR, "GBP", 1050, "123"),
            "expiry_month must be between 1 and 12"),
        Arguments.of("missing expiry year",
            new PaymentRequest(card, 12, null, "GBP", 1050, "123"), "expiry_year is required"),
        Arguments.of("expired last month",
            new PaymentRequest(card, lastMonth.getMonthValue(), lastMonth.getYear(), "GBP", 1050, "123"),
            "expiry date must be in the future"),
        Arguments.of("expires this month",
            new PaymentRequest(card, thisMonth.getMonthValue(), thisMonth.getYear(), "GBP", 1050, "123"),
            "expiry date must be in the future"),
        Arguments.of("missing currency",
            new PaymentRequest(card, 12, NEXT_YEAR, null, 1050, "123"), "currency is required"),
        Arguments.of("unsupported currency",
            new PaymentRequest(card, 12, NEXT_YEAR, "JPY", 1050, "123"),
            "currency must be one of GBP, USD or EUR"),
        Arguments.of("lowercase currency",
            new PaymentRequest(card, 12, NEXT_YEAR, "gbp", 1050, "123"),
            "currency must be one of GBP, USD or EUR"),
        Arguments.of("missing amount",
            new PaymentRequest(card, 12, NEXT_YEAR, "GBP", null, "123"), "amount is required"),
        Arguments.of("zero amount",
            new PaymentRequest(card, 12, NEXT_YEAR, "GBP", 0, "123"), "amount must be greater than 0"),
        Arguments.of("negative amount",
            new PaymentRequest(card, 12, NEXT_YEAR, "GBP", -100, "123"), "amount must be greater than 0"),
        Arguments.of("missing cvv",
            new PaymentRequest(card, 12, NEXT_YEAR, "GBP", 1050, null), "cvv is required"),
        Arguments.of("cvv too short",
            new PaymentRequest(card, 12, NEXT_YEAR, "GBP", 1050, "12"), "cvv must be 3-4 digits"),
        Arguments.of("cvv too long",
            new PaymentRequest(card, 12, NEXT_YEAR, "GBP", 1050, "12345"), "cvv must be 3-4 digits"));
  }

  @Test
  void allErrorsAreReportedTogether() {
    PaymentRequest request = new PaymentRequest("123", 13, NEXT_YEAR, "JPY", 0, "1");
    assertThat(errors(request)).containsExactlyInAnyOrder(
        "card_number must be 14-19 digits",
        "expiry_month must be between 1 and 12",
        "currency must be one of GBP, USD or EUR",
        "amount must be greater than 0",
        "cvv must be 3-4 digits");
  }

  @Test
  void toStringNeverContainsFullCardNumberOrCvv() {
    PaymentRequest request = new PaymentRequest("4111111111111111", 12, NEXT_YEAR, "GBP", 1050, "987");
    String text = request.toString();
    assertThat(text).contains("****1111");
    assertThat(text).doesNotContain("4111111111111111");
    assertThat(text).doesNotContain("987");
  }

  private static PaymentRequest validRequest() {
    return new PaymentRequest("4111111111111111", 12, NEXT_YEAR, "GBP", 1050, "123");
  }

  private static List<String> errors(PaymentRequest request) {
    return validator.validate(request).stream()
        .map(ConstraintViolation::getMessage)
        .toList();
  }
}
