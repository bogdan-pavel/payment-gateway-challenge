package com.checkout.payment.gateway.client;

import com.checkout.payment.gateway.exception.BankUnavailableException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;

/**
 * Calls the acquiring bank. Uses the RestTemplate bean from ApplicationConfiguration,
 * which has 10 second connect and read timeouts.
 */
@Component
public class BankClient {

  private static final Logger LOG = LoggerFactory.getLogger(BankClient.class);

  private final RestTemplate restTemplate;
  private final String paymentsUrl;

  public BankClient(RestTemplate restTemplate, @Value("${bank.url}") String bankUrl) {
    this.restTemplate = restTemplate;
    this.paymentsUrl = bankUrl + "/payments";
  }

  /**
   * Sends the payment to the bank.
   *
   * @throws BankUnavailableException if the bank returns an error status (e.g. 503),
   *     times out, cannot be reached, or returns an empty body
   */
  public BankPaymentResponse authorize(BankPaymentRequest request) {
    BankPaymentResponse response;
    try {
      response = restTemplate.postForObject(paymentsUrl, request, BankPaymentResponse.class);
    } catch (RestClientException ex) {
      // Log the failure only, never the request: it contains card details
      LOG.warn("Acquiring bank call failed: {}", ex.getClass().getSimpleName());
      throw new BankUnavailableException("Acquiring bank is unavailable", ex);
    }
    if (response == null) {
      throw new BankUnavailableException("Acquiring bank returned an empty response", null);
    }
    return response;
  }
}
