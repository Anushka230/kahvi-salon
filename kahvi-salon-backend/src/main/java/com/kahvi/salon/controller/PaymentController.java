package com.kahvi.salon.controller;

import com.kahvi.salon.dto.AppointmentResponse;
import com.kahvi.salon.dto.CheckoutResponse;
import com.kahvi.salon.dto.MockPaymentRequest;
import com.kahvi.salon.dto.PhoneRequest;
import com.kahvi.salon.dto.RazorpayVerifyRequest;
import com.kahvi.salon.service.PaymentService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

@RestController
@Tag(name = "Payments")
public class PaymentController {

    private final PaymentService payments;

    public PaymentController(PaymentService payments) {
        this.payments = payments;
    }

    @PostMapping("/api/appointments/{referenceNumber}/checkout")
    @Operation(summary = "Start online card payment for a booking (needs reference + booking phone). Returns the hosted checkout URL.")
    public CheckoutResponse checkout(@PathVariable String referenceNumber, @Valid @RequestBody PhoneRequest request) {
        return payments.startCheckout(referenceNumber, request.phone());
    }

    /** Called by Stripe. Authenticated by the signature header, not by a login. */
    @PostMapping("/api/payments/stripe/webhook")
    @Operation(summary = "Stripe webhook (signature verified)")
    public String stripeWebhook(@RequestBody String payload, @RequestHeader(value = "Stripe-Signature", required = false) String signature) {
        payments.handleStripeWebhook(payload, signature);
        return "ok";
    }

    @PostMapping("/api/payments/razorpay/verify")
    @Operation(summary = "Razorpay popup success: verify signature and record the payment")
    public AppointmentResponse razorpayVerify(@Valid @RequestBody RazorpayVerifyRequest request) {
        return payments.verifyRazorpayPayment(request.reference(), request.orderId(), request.paymentId(), request.signature());
    }

    @PostMapping("/api/payments/razorpay/webhook")
    @Operation(summary = "Razorpay webhook (signature verified)")
    public String razorpayWebhook(@RequestBody String payload, @RequestHeader(value = "X-Razorpay-Signature", required = false) String signature) {
        payments.handleRazorpayWebhook(payload, signature);
        return "ok";
    }

    @PostMapping("/api/payments/mock/complete")
    @Operation(summary = "Complete a MOCK checkout (only exists when the mock gateway is enabled; used in dev/test)")
    public AppointmentResponse mockComplete(@Valid @RequestBody MockPaymentRequest request) {
        return payments.completeMockPayment(request.reference(), request.session());
    }
}
