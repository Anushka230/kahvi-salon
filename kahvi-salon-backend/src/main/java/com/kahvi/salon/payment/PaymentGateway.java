package com.kahvi.salon.payment;

/** Online-payment provider. Implementations: {@link StripePaymentGateway}, {@link MockPaymentGateway}, {@link DisabledPaymentGateway}. */
public interface PaymentGateway {
    /** STRIPE, RAZORPAY, MOCK or NONE. */
    String providerName();
    boolean enabled();
    CheckoutResult createCheckout(CheckoutRequest request);

    record CheckoutRequest(String reference, String serviceName, long amountCents, String currency, String customerEmail,
                           String successUrl, String cancelUrl) { }

    /** url is set for redirect-style providers (Stripe/mock); keyId/amount/currency for popup-style ones (Razorpay). */
    record CheckoutResult(String sessionId, String url, String keyId, long amount, String currency) {
        public CheckoutResult(String sessionId, String url) { this(sessionId, url, null, 0, null); }
    }
}
