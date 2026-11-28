package com.kahvi.salon.payment;

import com.kahvi.salon.exception.BusinessRuleException;

/** Used when neither Stripe keys nor the mock are configured: online payment is simply not offered. */
public class DisabledPaymentGateway implements PaymentGateway {
    @Override public String providerName() { return "NONE"; }
    @Override public boolean enabled() { return false; }

    @Override
    public CheckoutResult createCheckout(CheckoutRequest request) {
        throw new BusinessRuleException("Online payment is not available. Please pay at the salon.");
    }
}
