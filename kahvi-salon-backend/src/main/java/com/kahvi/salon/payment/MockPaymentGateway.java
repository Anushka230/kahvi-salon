package com.kahvi.salon.payment;

import java.util.UUID;

/** Local/test provider: sends the customer to a fake payment page in the frontend (no money moves). Never enabled in production by default. */
public class MockPaymentGateway implements PaymentGateway {

    private final String appBaseUrl;

    public MockPaymentGateway(String appBaseUrl) {
        this.appBaseUrl = appBaseUrl.endsWith("/") ? appBaseUrl.substring(0, appBaseUrl.length() - 1) : appBaseUrl;
    }

    @Override public String providerName() { return "MOCK"; }
    @Override public boolean enabled() { return true; }

    @Override
    public CheckoutResult createCheckout(CheckoutRequest r) {
        String session = "mock_" + UUID.randomUUID();
        return new CheckoutResult(session, appBaseUrl + "/pay/mock?ref=" + r.reference() + "&session=" + session);
    }
}
