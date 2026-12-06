package com.checkout.payment.gateway.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.checkout.payment.gateway.client.BankClient;
import com.checkout.payment.gateway.client.BankPaymentRequest;
import com.checkout.payment.gateway.client.BankPaymentResponse;
import com.checkout.payment.gateway.enums.PaymentStatus;
import com.checkout.payment.gateway.exception.BankUnavailableException;
import com.checkout.payment.gateway.model.PaymentRequest;
import com.checkout.payment.gateway.model.PaymentResponse;
import com.checkout.payment.gateway.repository.PaymentsRepository;
import java.time.YearMonth;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class PaymentGatewayServiceTest {

  private static final int NEXT_YEAR = YearMonth.now().getYear() + 1;

  @Mock
  private BankClient bankClient;
  @Mock
  private PaymentsRepository paymentsRepository;
  @InjectMocks
  private PaymentGatewayService service;

  @Test
  void authorizedByBankIsStoredAndReturnedAsAuthorized() {
    when(bankClient.authorize(any())).thenReturn(new BankPaymentResponse(true, "auth-code"));

    PaymentResponse payment = service.processPayment(request("4111111111111111"));

    assertThat(payment.id()).isNotNull();
    assertThat(payment.status()).isEqualTo(PaymentStatus.AUTHORIZED);
    assertThat(payment.cardNumberLastFour()).isEqualTo("1111");
    assertThat(payment.expiryMonth()).isEqualTo(4);
    assertThat(payment.expiryYear()).isEqualTo(NEXT_YEAR);
    assertThat(payment.currency()).isEqualTo("GBP");
    assertThat(payment.amount()).isEqualTo(1050);
    verify(paymentsRepository).add(payment);
  }

  @Test
  void declinedByBankIsStoredAndReturnedAsDeclined() {
    when(bankClient.authorize(any())).thenReturn(new BankPaymentResponse(false, ""));

    PaymentResponse payment = service.processPayment(request("4111111111111112"));

    assertThat(payment.status()).isEqualTo(PaymentStatus.DECLINED);
    verify(paymentsRepository).add(payment);
  }

  @Test
  void bankUnavailableIsPropagatedAndNothingIsStored() {
    when(bankClient.authorize(any()))
        .thenThrow(new BankUnavailableException("Acquiring bank is unavailable", null));

    assertThatThrownBy(() -> service.processPayment(request("4111111111111110")))
        .isInstanceOf(BankUnavailableException.class);
    verify(paymentsRepository, never()).add(any());
  }

  @Test
  void bankReceivesTheCardDetailsInItsOwnFormat() {
    when(bankClient.authorize(any())).thenReturn(new BankPaymentResponse(true, "auth-code"));

    service.processPayment(request("4111111111111111"));

    ArgumentCaptor<BankPaymentRequest> sent = ArgumentCaptor.forClass(BankPaymentRequest.class);
    verify(bankClient).authorize(sent.capture());
    assertThat(sent.getValue().cardNumber()).isEqualTo("4111111111111111");
    assertThat(sent.getValue().expiryDate()).isEqualTo("04/" + NEXT_YEAR);
    assertThat(sent.getValue().currency()).isEqualTo("GBP");
    assertThat(sent.getValue().amount()).isEqualTo(1050);
    assertThat(sent.getValue().cvv()).isEqualTo("123");
  }

  private static PaymentRequest request(String cardNumber) {
    return new PaymentRequest(cardNumber, 4, NEXT_YEAR, "GBP", 1050, "123");
  }
}
