package com.kahvi.salon.config;

import com.kahvi.salon.payment.DisabledPaymentGateway;
import com.kahvi.salon.payment.MockPaymentGateway;
import com.kahvi.salon.payment.PaymentGateway;
import com.kahvi.salon.payment.StripePaymentGateway;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Razorpay when RAZORPAY_KEY_ID/RAZORPAY_KEY_SECRET are set; else Stripe when STRIPE_SECRET_KEY is set; otherwise the mock if explicitly enabled (dev/test); otherwise online payment is off. */
@Configuration
public class PaymentConfig {

    private static final Logger log = LoggerFactory.getLogger(PaymentConfig.class);

    @Bean
    PaymentGateway paymentGateway(AppProperties.Stripe stripe, AppProperties.Razorpay razorpay, AppProperties.Payments payments,
                                  com.fasterxml.jackson.databind.ObjectMapper mapper) {
        if (razorpay.configured()) {
            log.info("Online payments: Razorpay");
            return new com.kahvi.salon.payment.RazorpayPaymentGateway(razorpay.keyId(), razorpay.keySecret(), mapper);
        }
        if (stripe.secretKey() != null && !stripe.secretKey().isBlank()) {
            log.info("Online payments: Stripe");
            return new StripePaymentGateway(stripe.secretKey());
        }
        if (payments.mockEnabled()) {
            log.warn("Online payments: MOCK gateway (no money moves). Set STRIPE_SECRET_KEY for real payments.");
            return new MockPaymentGateway(payments.appBaseUrl());
        }
        log.info("Online payments: disabled (no STRIPE_SECRET_KEY). Customers can only pay at the salon.");
        return new DisabledPaymentGateway();
    }
}
