package com.checkout.payment.gateway.exception;

import com.checkout.payment.gateway.model.ErrorResponse;
import com.checkout.payment.gateway.model.RejectedPaymentResponse;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.support.DefaultMessageSourceResolvable;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;

@ControllerAdvice
public class CommonExceptionHandler {

  private static final Logger LOG = LoggerFactory.getLogger(CommonExceptionHandler.class);

  /**
   * An unknown payment id is an ordinary client mistake, not a server error:
   * logged at INFO without a stack trace.
   */
  @ExceptionHandler(EventProcessingException.class)
  public ResponseEntity<ErrorResponse> handleException(EventProcessingException ex) {
    LOG.info("{}", ex.getMessage());
    return new ResponseEntity<>(new ErrorResponse("Page not found"),
        HttpStatus.NOT_FOUND);
  }

  /**
   * The bank returned an error (e.g. 503), timed out or could not be reached.
   * The merchant's request was valid, so this is not Rejected: 502 Bad Gateway, nothing stored.
   */
  @ExceptionHandler(BankUnavailableException.class)
  public ResponseEntity<ErrorResponse> handleBankUnavailable(BankUnavailableException ex) {
    LOG.warn("Payment not processed: {}", ex.getMessage());
    return new ResponseEntity<>(new ErrorResponse("Acquiring bank is unavailable, please retry later"),
        HttpStatus.BAD_GATEWAY);
  }

  /**
   * A request body that fails Bean Validation (@Valid) is Rejected: 400, and the bank is not called.
   * Only the constraint messages are returned and logged, never the rejected values,
   * so card numbers and CVVs cannot leak into responses or logs.
   */
  @ExceptionHandler(MethodArgumentNotValidException.class)
  public ResponseEntity<RejectedPaymentResponse> handleValidationException(
      MethodArgumentNotValidException ex) {
    List<String> errors = ex.getBindingResult().getAllErrors().stream()
        .map(DefaultMessageSourceResolvable::getDefaultMessage)
        .sorted()
        .toList();
    LOG.info("Payment rejected: {} validation error(s)", errors.size());
    return new ResponseEntity<>(new RejectedPaymentResponse(errors), HttpStatus.BAD_REQUEST);
  }

  /**
   * A body that is not valid JSON, or has a wrong type (e.g. "amount": "abc"), never reaches
   * validation. It is also Rejected. The exception message is not echoed back because it can
   * contain parts of the request body.
   */
  @ExceptionHandler(HttpMessageNotReadableException.class)
  public ResponseEntity<RejectedPaymentResponse> handleUnreadableBody(
      HttpMessageNotReadableException ex) {
    LOG.info("Payment rejected: request body could not be read");
    return new ResponseEntity<>(
        new RejectedPaymentResponse(List.of("request body is malformed or has invalid field types")),
        HttpStatus.BAD_REQUEST);
  }
}
