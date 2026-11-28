package com.kahvi.salon.payment;

/** Online-payment provider. Implementations: {@link StripePaymentGateway}, {@link MockPaymentGateway}, {@link DisabledPaymentGateway}. */
public interface PaymentGateway {
    /** STRIPE, MOCK or NONE. */
    String providerName();
    boolean enabled();
    CheckoutResult createCheckout(CheckoutRequest request);

    record CheckoutRequest(String reference, String serviceName, long amountCents, String currency, String customerEmail,
                           String successUrl, String cancelUrl) { }

    record CheckoutResult(String sessionId, String url) { }
}
