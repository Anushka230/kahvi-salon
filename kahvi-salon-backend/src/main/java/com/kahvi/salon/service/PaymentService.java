package com.kahvi.salon.service;

import com.kahvi.salon.dto.AppointmentResponse;
import com.kahvi.salon.dto.CheckoutResponse;

public interface PaymentService {
    /** Creates a hosted checkout for an online-card booking. Needs the reference number AND the booking phone number. */
    CheckoutResponse startCheckout(String referenceNumber, String phone);

    /** Verifies the Stripe signature, then records the payment. Safe to call repeatedly with the same event. */
    void handleStripeWebhook(String payload, String signatureHeader);

    /** Razorpay popup finished: verifies the HMAC signature (order_id|payment_id), then records the payment. */
    AppointmentResponse verifyRazorpayPayment(String reference, String orderId, String paymentId, String signature);

    /** Razorpay webhook (X-Razorpay-Signature over the raw body). */
    void handleRazorpayWebhook(String payload, String signatureHeader);

    /** Dev/test only: completes a mock checkout. */
    AppointmentResponse completeMockPayment(String referenceNumber, String sessionId);

    /** Cancels unpaid online bookings whose payment window has passed, releasing their time slot. */
    int expireStaleHolds();
}
