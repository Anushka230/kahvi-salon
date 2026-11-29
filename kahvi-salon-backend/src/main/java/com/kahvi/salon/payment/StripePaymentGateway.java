package com.kahvi.salon.payment;

import com.kahvi.salon.exception.ApiException;
import com.stripe.Stripe;
import com.stripe.exception.StripeException;
import com.stripe.model.checkout.Session;
import com.stripe.param.checkout.SessionCreateParams;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;

import java.time.Instant;

/** Stripe Checkout (hosted payment page). Card details never reach this server. The API key comes from the environment only. */
public class StripePaymentGateway implements PaymentGateway {

    private static final Logger log = LoggerFactory.getLogger(StripePaymentGateway.class);
    /** Stripe requires a checkout session to live at least 30 minutes. */
    private static final long SESSION_TTL_SECONDS = 31 * 60;

    public StripePaymentGateway(String secretKey) {
        Stripe.apiKey = secretKey;
    }

    @Override public String providerName() { return "STRIPE"; }
    @Override public boolean enabled() { return true; }

    @Override
    public CheckoutResult createCheckout(CheckoutRequest r) {
        SessionCreateParams params = SessionCreateParams.builder()
                .setMode(SessionCreateParams.Mode.PAYMENT)
                .setSuccessUrl(r.successUrl())
                .setCancelUrl(r.cancelUrl())
                .setClientReferenceId(r.reference())
                .setCustomerEmail(r.customerEmail())
                .putMetadata("appointment_reference", r.reference())
                .setExpiresAt(Instant.now().getEpochSecond() + SESSION_TTL_SECONDS)
                .addLineItem(SessionCreateParams.LineItem.builder()
                        .setQuantity(1L)
                        .setPriceData(SessionCreateParams.LineItem.PriceData.builder()
                                .setCurrency(r.currency())
                                .setUnitAmount(r.amountCents())
                                .setProductData(SessionCreateParams.LineItem.PriceData.ProductData.builder()
                                        .setName(r.serviceName() + " (" + r.reference() + ")").build())
                                .build())
                        .build())
                .build();
        try {
            Session session = Session.create(params);
            return new CheckoutResult(session.getId(), session.getUrl());
        } catch (StripeException e) {
            log.error("Stripe checkout creation failed: {}", e.getMessage());
            throw new ApiException(HttpStatus.BAD_GATEWAY, "The payment provider is unavailable right now. Please try again or pay at the salon.");
        }
    }
}
