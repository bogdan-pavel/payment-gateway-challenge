package com.checkout.payment.gateway.controller;

import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.notNullValue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.checkout.payment.gateway.client.BankClient;
import com.checkout.payment.gateway.client.BankPaymentResponse;
import com.checkout.payment.gateway.enums.PaymentStatus;
import com.checkout.payment.gateway.exception.BankUnavailableException;
import com.checkout.payment.gateway.model.PaymentResponse;
import com.checkout.payment.gateway.repository.PaymentsRepository;
import com.jayway.jsonpath.JsonPath;
import java.time.YearMonth;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

@SpringBootTest
@AutoConfigureMockMvc
class PaymentGatewayControllerTest {

  private static final int NEXT_YEAR = YearMonth.now().getYear() + 1;

  @Autowired
  private MockMvc mvc;
  @Autowired
  PaymentsRepository paymentsRepository;
  @MockBean
  private BankClient bankClient;

  @Test
  void whenPaymentWithIdExistThenCorrectPaymentIsReturned() throws Exception {
    PaymentResponse payment = new PaymentResponse(
        UUID.randomUUID(), PaymentStatus.AUTHORIZED, "4321", 12, 2024, "USD", 10);

    paymentsRepository.add(payment);

    mvc.perform(get("/payments/" + payment.id()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value(payment.status().getName()))
        .andExpect(jsonPath("$.card_number_last_four").value(payment.cardNumberLastFour()))
        .andExpect(jsonPath("$.expiry_month").value(payment.expiryMonth()))
        .andExpect(jsonPath("$.expiry_year").value(payment.expiryYear()))
        .andExpect(jsonPath("$.currency").value(payment.currency()))
        .andExpect(jsonPath("$.amount").value(payment.amount()));
  }

  @Test
  void whenPaymentWithIdDoesNotExistThen404IsReturned() throws Exception {
    mvc.perform(get("/payments/" + UUID.randomUUID()))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.message").value("Page not found"));
  }

  @Test
  void whenBankAuthorizesThen201AndPaymentCanBeRetrieved() throws Exception {
    when(bankClient.authorize(any())).thenReturn(new BankPaymentResponse(true, "auth-code"));

      String body = mvc.perform(postPayment(validPayment("4111111111111111")))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.id", notNullValue()))
        .andExpect(jsonPath("$.status").value("Authorized"))
        .andExpect(jsonPath("$.card_number_last_four").value("1111"))
        .andExpect(jsonPath("$.card_number").doesNotExist())
        .andExpect(jsonPath("$.cvv").doesNotExist())
        .andReturn().getResponse().getContentAsString();

    String id = JsonPath.read(body, "$.id");
    mvc.perform(get("/payments/" + id))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("Authorized"))
        .andExpect(jsonPath("$.card_number_last_four").value("1111"));
  }

  @Test
  void whenBankDeclinesThen201WithDeclinedStatus() throws Exception {
    when(bankClient.authorize(any())).thenReturn(new BankPaymentResponse(false, ""));

    mvc.perform(postPayment(validPayment("4111111111111112")))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.status").value("Declined"));
  }

  @Test
  void whenRequestIsInvalidThen400RejectedAndBankIsNotCalled() throws Exception {
    String invalid = """
        {"card_number": "123", "expiry_month": 13, "expiry_year": %d,
         "currency": "JPY", "amount": 1050, "cvv": "123"}
        """.formatted(NEXT_YEAR);

    mvc.perform(postPayment(invalid))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.status").value("Rejected"))
        .andExpect(jsonPath("$.errors", hasItem("card_number must be 14-19 digits")))
        .andExpect(jsonPath("$.errors", hasItem("currency must be one of GBP, USD or EUR")));
    verifyNoInteractions(bankClient);
  }

  @Test
  void whenBodyIsMalformedThen400Rejected() throws Exception {
    mvc.perform(postPayment("{\"amount\": \"not-a-number\""))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.status").value("Rejected"));
    verifyNoInteractions(bankClient);
  }

  @Test
  void whenBankIsUnavailableThen502() throws Exception {
    when(bankClient.authorize(any()))
        .thenThrow(new BankUnavailableException("Acquiring bank is unavailable", null));

    mvc.perform(postPayment(validPayment("4111111111111110")))
        .andExpect(status().isBadGateway())
        .andExpect(jsonPath("$.message").value("Acquiring bank is unavailable, please retry later"));
  }

  private static String validPayment(String cardNumber) {
    return """
        {"card_number": "%s", "expiry_month": 4, "expiry_year": %d,
         "currency": "GBP", "amount": 1050, "cvv": "123"}
        """.formatted(cardNumber, NEXT_YEAR);
  }

  private static MockHttpServletRequestBuilder postPayment(String json) {
    return post("/payments")
        .contentType(MediaType.APPLICATION_JSON)
        .content(json);
  }
}
