package com.kahvi.salon.payment;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.kahvi.salon.exception.ApiException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;
import java.util.Map;

/**
 * Razorpay Standard Checkout. The server creates an Order (amount comes from the database); the browser opens Razorpay's
 * hosted checkout popup with the public key id + order id, so card details never reach this server. The key SECRET stays
 * on the server (environment only) and is used to create orders and to verify the payment signature.
 */
public class RazorpayPaymentGateway implements PaymentGateway {

    private static final Logger log = LoggerFactory.getLogger(RazorpayPaymentGateway.class);
    private final String keyId;
    private final String keySecret;
    private final ObjectMapper mapper;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();

    public RazorpayPaymentGateway(String keyId, String keySecret, ObjectMapper mapper) {
        this.keyId = keyId;
        this.keySecret = keySecret;
        this.mapper = mapper;
    }

    @Override public String providerName() { return "RAZORPAY"; }
    @Override public boolean enabled() { return true; }

    @Override
    public CheckoutResult createCheckout(CheckoutRequest r) {
        try {
            String body = mapper.writeValueAsString(Map.of(
                    "amount", r.amountCents(), "currency", r.currency().toUpperCase(),
                    "receipt", r.reference(), "notes", Map.of("appointment_reference", r.reference())));
            String auth = Base64.getEncoder().encodeToString((keyId + ":" + keySecret).getBytes(StandardCharsets.UTF_8));
            HttpRequest req = HttpRequest.newBuilder(URI.create("https://api.razorpay.com/v1/orders"))
                    .timeout(Duration.ofSeconds(15)).header("Authorization", "Basic " + auth).header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(body)).build();
            HttpResponse<String> res = http.send(req, HttpResponse.BodyHandlers.ofString());
            if (res.statusCode() / 100 != 2) {
                log.error("Razorpay order creation failed: HTTP {} {}", res.statusCode(), res.body());
                throw new ApiException(HttpStatus.BAD_GATEWAY, "The payment provider is unavailable right now. Please try again or pay at the salon.");
            }
            JsonNode order = mapper.readTree(res.body());
            return new CheckoutResult(order.path("id").asText(), null, keyId, r.amountCents(), r.currency().toUpperCase());
        } catch (ApiException e) {
            throw e;
        } catch (Exception e) {
            log.error("Razorpay order creation error: {}", e.toString());
            throw new ApiException(HttpStatus.BAD_GATEWAY, "The payment provider is unavailable right now. Please try again or pay at the salon.");
        }
    }
}
