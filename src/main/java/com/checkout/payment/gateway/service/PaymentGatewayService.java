package com.checkout.payment.gateway.service;

import com.checkout.payment.gateway.client.BankClient;
import com.checkout.payment.gateway.client.BankPaymentRequest;
import com.checkout.payment.gateway.client.BankPaymentResponse;
import com.checkout.payment.gateway.enums.PaymentStatus;
import com.checkout.payment.gateway.exception.EventProcessingException;
import com.checkout.payment.gateway.model.PaymentRequest;
import com.checkout.payment.gateway.model.PaymentResponse;
import com.checkout.payment.gateway.repository.PaymentsRepository;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

@Service
public class PaymentGatewayService {

  private static final Logger LOG = LoggerFactory.getLogger(PaymentGatewayService.class);

  private final PaymentsRepository paymentsRepository;
  private final BankClient bankClient;

  public PaymentGatewayService(PaymentsRepository paymentsRepository, BankClient bankClient) {
    this.paymentsRepository = paymentsRepository;
    this.bankClient = bankClient;
  }

  public PaymentResponse getPaymentById(UUID id) {
    LOG.debug("Requesting access to to payment with ID {}", id);
    return paymentsRepository.get(id).orElseThrow(() -> new EventProcessingException("No payment with id " + id));
  }

  /**
   * Sends a validated payment to the acquiring bank, stores the outcome and returns it.
   * Only payments that reach the bank get here, so the status is Authorized or Declined.
   * If the bank is unavailable, BankUnavailableException propagates and nothing is stored.
   */
  public PaymentResponse processPayment(PaymentRequest request) {
    BankPaymentResponse bankResponse = bankClient.authorize(BankPaymentRequest.from(request));

    PaymentResponse payment = new PaymentResponse(
        UUID.randomUUID(),
        bankResponse.authorized() ? PaymentStatus.AUTHORIZED : PaymentStatus.DECLINED,
        lastFour(request.cardNumber()),
        request.expiryMonth(),
        request.expiryYear(),
        request.currency(),
        request.amount());

    paymentsRepository.add(payment);
    LOG.info("Payment {} processed with status {}", payment.id(), payment.status());
    return payment;
  }

  private static String lastFour(String cardNumber) {
    return cardNumber.substring(cardNumber.length() - 4);
  }
}
