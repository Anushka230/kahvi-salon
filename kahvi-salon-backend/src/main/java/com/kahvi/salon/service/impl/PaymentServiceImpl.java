package com.kahvi.salon.service.impl;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.kahvi.salon.config.AppProperties;
import com.kahvi.salon.dto.AppointmentResponse;
import com.kahvi.salon.dto.CheckoutResponse;
import com.kahvi.salon.entity.*;
import com.kahvi.salon.exception.ApiException;
import com.kahvi.salon.exception.BusinessRuleException;
import com.kahvi.salon.exception.NotFoundException;
import com.kahvi.salon.mapper.AppointmentMapper;
import com.kahvi.salon.payment.PaymentGateway;
import com.kahvi.salon.repository.AppointmentRepository;
import com.kahvi.salon.repository.PaymentRepository;
import com.kahvi.salon.service.PaymentService;
import com.kahvi.salon.sms.AdminAlertEvent;
import com.kahvi.salon.validation.PhoneNumbers;
import com.stripe.exception.SignatureVerificationException;
import com.stripe.net.Webhook;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;

@Service
@Transactional
public class PaymentServiceImpl implements PaymentService {

    private static final Logger log = LoggerFactory.getLogger(PaymentServiceImpl.class);
    private static final long WEBHOOK_TOLERANCE_SECONDS = 300;

    private final AppointmentRepository appointments;
    private final PaymentRepository payments;
    private final PaymentGateway gateway;
    private final AppProperties.Stripe stripe;
    private final AppProperties.Razorpay razorpay;
    private final AppProperties.Payments cfg;
    private final AppointmentMapper mapper;
    private final ApplicationEventPublisher events;
    private final ObjectMapper json;
    private final Clock clock;

    public PaymentServiceImpl(AppointmentRepository appointments, PaymentRepository payments, PaymentGateway gateway,
                              AppProperties.Stripe stripe, AppProperties.Razorpay razorpay, AppProperties.Payments cfg, AppointmentMapper mapper,
                              ApplicationEventPublisher events, ObjectMapper json, Clock clock) {
        this.appointments = appointments;
        this.payments = payments;
        this.gateway = gateway;
        this.stripe = stripe;
        this.razorpay = razorpay;
        this.cfg = cfg;
        this.mapper = mapper;
        this.events = events;
        this.json = json;
        this.clock = clock;
    }

    // ------------------------------------------------------------------ customer starts paying
    @Override
    public CheckoutResponse startCheckout(String reference, String phone) {
        Appointment a = findOwned(reference, phone);
        if (a.getPaymentMethod() != PaymentMethod.ONLINE_CARD) throw new BusinessRuleException("This booking is not set up for online payment.");
        if (a.getPaymentStatus() == PaymentStatus.PAID) throw new BusinessRuleException("This booking has already been paid.");
        if (!a.getStatus().isActive()) throw new BusinessRuleException("This booking has expired or was cancelled. Please make a new booking.");
        if (!gateway.enabled()) throw new BusinessRuleException("Online payment is not available right now. Please pay at the salon.");
        BigDecimal price = a.getPriceSnapshot();   // the price recorded from the database at booking time, never from the client
        if (price == null || price.signum() <= 0) throw new BusinessRuleException("This service has no listed price, so it can't be paid online.");

        String base = trimSlash(cfg.appBaseUrl());
        PaymentGateway.CheckoutResult result = gateway.createCheckout(new PaymentGateway.CheckoutRequest(
                a.getReferenceNumber(), a.getService().getName(), cents(price), "usd", a.getCustomer().getEmail(),
                base + "/booking/confirmation?ref=" + a.getReferenceNumber() + "&paid=1",
                base + "/booking/confirmation?ref=" + a.getReferenceNumber() + "&cancelled=1"));
        a.setCheckoutSessionId(result.sessionId());
        appointments.save(a);
        return new CheckoutResponse(result.url(), gateway.providerName(), result.keyId(), result.keyId() == null ? null : result.sessionId(), result.amount(), result.currency());
    }

    private Appointment findOwned(String reference, String phone) {
        String normalized = PhoneNumbers.normalize(phone);
        Appointment a = normalized == null ? null : appointments.findByReferenceNumber(reference.trim().toUpperCase()).orElse(null);
        if (a == null || !a.getCustomer().getPhone().equals(normalized)) {
            throw new NotFoundException("Appointment not found. Check the reference number and phone number.");
        }
        return a;
    }

    // ------------------------------------------------------------------ Stripe webhook
    @Override
    public void handleStripeWebhook(String payload, String signatureHeader) {
        String secret = stripe.webhookSecret();
        if (secret == null || secret.isBlank()) throw new ApiException(HttpStatus.BAD_REQUEST, "Webhook is not configured");
        if (payload == null || signatureHeader == null) throw new ApiException(HttpStatus.BAD_REQUEST, "Missing signature");
        try {
            if (!Webhook.Signature.verifyHeader(payload, signatureHeader, secret, WEBHOOK_TOLERANCE_SECONDS)) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "Invalid signature");
            }
        } catch (SignatureVerificationException e) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Invalid signature");
        }

        JsonNode root;
        try {
            root = json.readTree(payload);
        } catch (IOException e) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Malformed event");
        }
        String type = root.path("type").asText("");
        JsonNode obj = root.path("data").path("object");
        switch (type) {
            case "checkout.session.completed", "checkout.session.async_payment_succeeded" -> {
                if (!"paid".equals(obj.path("payment_status").asText())) return;   // e.g. delayed methods still pending
                String ref = obj.path("metadata").path("appointment_reference").asText(obj.path("client_reference_id").asText(""));
                recordOnlinePayment(ref, obj.path("id").asText(), obj.path("amount_total").asLong(-1), obj.path("currency").asText(""));
            }
            case "checkout.session.expired" -> appointments.findByCheckoutSessionId(obj.path("id").asText("")).ifPresent(a -> {
                if (a.getStatus() == AppointmentStatus.PENDING && a.getPaymentStatus() == PaymentStatus.UNPAID) cancelHold(a);
            });
            default -> log.debug("Ignoring Stripe event {}", type);
        }
    }

    // ------------------------------------------------------------------ Razorpay
    @Override
    public AppointmentResponse verifyRazorpayPayment(String reference, String orderId, String paymentId, String signature) {
        if (!"RAZORPAY".equals(gateway.providerName())) throw new NotFoundException("Not found");
        Appointment a = appointments.findByReferenceNumber(reference.trim().toUpperCase()).orElseThrow(() -> new NotFoundException("Not found"));
        if (a.getCheckoutSessionId() == null || !a.getCheckoutSessionId().equals(orderId)) throw new NotFoundException("Not found");
        if (!hmacOk(orderId + "|" + paymentId, razorpay.keySecret(), signature)) throw new ApiException(HttpStatus.BAD_REQUEST, "Payment signature could not be verified");
        if (a.getPriceSnapshot() == null) throw new BusinessRuleException("No price to pay");
        recordOnlinePayment(a.getReferenceNumber(), paymentId, cents(a.getPriceSnapshot()), "usd");   // the order was created for exactly this amount
        return mapper.toPublic(a);
    }

    @Override
    public void handleRazorpayWebhook(String payload, String signatureHeader) {
        String secret = razorpay.webhookSecret();
        if (secret == null || secret.isBlank()) throw new ApiException(HttpStatus.BAD_REQUEST, "Webhook is not configured");
        if (payload == null || signatureHeader == null || !hmacOk(payload, secret, signatureHeader)) throw new ApiException(HttpStatus.BAD_REQUEST, "Invalid signature");
        JsonNode root;
        try { root = json.readTree(payload); } catch (IOException e) { throw new ApiException(HttpStatus.BAD_REQUEST, "Malformed event"); }
        String event = root.path("event").asText("");
        if (!event.equals("payment.captured") && !event.equals("order.paid")) { log.debug("Ignoring Razorpay event {}", event); return; }
        JsonNode pay = root.path("payload").path("payment").path("entity");
        String ref = pay.path("notes").path("appointment_reference").asText("");
        recordOnlinePayment(ref, pay.path("id").asText(), pay.path("amount").asLong(-1), pay.path("currency").asText(""));
    }

    private static boolean hmacOk(String data, String secret, String expectedHex) {
        try {
            javax.crypto.Mac mac = javax.crypto.Mac.getInstance("HmacSHA256");
            mac.init(new javax.crypto.spec.SecretKeySpec(secret.getBytes(java.nio.charset.StandardCharsets.UTF_8), "HmacSHA256"));
            byte[] calc = mac.doFinal(data.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (byte x : calc) sb.append(String.format("%02x", x));
            return java.security.MessageDigest.isEqual(sb.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8),
                    expectedHex == null ? new byte[0] : expectedHex.trim().toLowerCase().getBytes(java.nio.charset.StandardCharsets.UTF_8));
        } catch (java.security.GeneralSecurityException e) {
            return false;
        }
    }

    // ------------------------------------------------------------------ mock gateway (dev/test)
    @Override
    public AppointmentResponse completeMockPayment(String reference, String sessionId) {
        if (!"MOCK".equals(gateway.providerName())) throw new NotFoundException("Not found");
        Appointment a = appointments.findByReferenceNumber(reference.trim().toUpperCase()).orElseThrow(() -> new NotFoundException("Not found"));
        if (a.getCheckoutSessionId() == null || !a.getCheckoutSessionId().equals(sessionId)) throw new NotFoundException("Not found");
        if (a.getPriceSnapshot() == null) throw new BusinessRuleException("No price to pay");
        recordOnlinePayment(a.getReferenceNumber(), sessionId, cents(a.getPriceSnapshot()), "usd");
        return mapper.toPublic(a);
    }

    /** Idempotent: the provider session id is unique, so a replayed event never records a second payment. */
    void recordOnlinePayment(String reference, String sessionId, long amountCents, String currency) {
        Appointment a = appointments.findByReferenceNumber(reference).orElse(null);
        if (a == null) { log.warn("Payment event for unknown appointment {}", reference); return; }
        if (payments.existsByProviderReference(sessionId)) return;

        BigDecimal expected = a.getPriceSnapshot();
        if (expected == null || amountCents != cents(expected) || !"usd".equalsIgnoreCase(currency)) {
            log.error("Payment mismatch for {}: got {} {}, expected {}", reference, amountCents, currency, expected);
            events.publishEvent(new AdminAlertEvent(a.getId(), "PAYMENT_MISMATCH"));
            return;   // nothing is marked paid; the owner is alerted to check Stripe
        }
        Payment p = new Payment();
        p.setAppointment(a);
        p.setAmount(expected);
        p.setMethod("ONLINE_CARD");
        p.setProviderReference(sessionId);
        p.setCurrency("USD");
        p.setRecordedBy(gateway.providerName().toLowerCase());
        payments.save(p);

        if (a.getStatus() == AppointmentStatus.CANCELLED) {   // paid after the booking was cancelled or expired
            a.setPaymentStatus(PaymentStatus.REFUND_DUE);
            events.publishEvent(new AdminAlertEvent(a.getId(), "REFUND_DUE"));
        } else {
            a.setPaymentStatus(PaymentStatus.PAID);
            events.publishEvent(new AdminAlertEvent(a.getId(), "PAYMENT_RECEIVED"));
        }
        appointments.save(a);
    }

    // ------------------------------------------------------------------ abandoned checkouts
    @Override
    public int expireStaleHolds() {
        Instant cutoff = clock.instant().minus(Duration.ofMinutes(cfg.holdMinutes() > 0 ? cfg.holdMinutes() : 35));
        List<Appointment> stale = appointments.findStaleOnlineHolds(cutoff);
        stale.forEach(this::cancelHold);
        return stale.size();
    }

    private void cancelHold(Appointment a) {
        a.setStatus(AppointmentStatus.CANCELLED);
        a.setCancelledAt(clock.instant());
        a.setCancelledBy(CancelledBy.SYSTEM);
        a.setCancelReason("Online payment was not completed in time");
        appointments.save(a);   // frees the specialist's time slot
    }

    private static long cents(BigDecimal amount) {
        return amount.setScale(2, RoundingMode.HALF_UP).movePointRight(2).longValueExact();
    }

    private static String trimSlash(String s) {
        return s != null && s.endsWith("/") ? s.substring(0, s.length() - 1) : s;
    }
}
