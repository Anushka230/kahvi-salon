package com.kahvi.salon;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.kahvi.salon.dto.StaffRequest;
import com.kahvi.salon.dto.TimeWindowDto;
import com.kahvi.salon.service.PaymentService;
import com.kahvi.salon.service.StaffService;
import com.kahvi.salon.sms.MockSmsService;
import com.kahvi.salon.sms.SmsService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.time.*;
import java.util.*;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class PaymentFlowIntegrationTest extends AbstractIntegrationTest {

    static final ZoneId CHI = ZoneId.of("America/Chicago");
    static final String WEBHOOK_SECRET = "whsec_test_secret_for_unit_tests";

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired JdbcTemplate jdbc;
    @Autowired StaffService staffService;
    @Autowired PaymentService paymentService;
    @Autowired SmsService sms;

    UUID pricedService;
    UUID unpricedService;
    UUID staffId;
    LocalDate monday;
    String token;

    @BeforeEach
    void setUp() throws Exception {
        jdbc.execute("TRUNCATE admin_notifications, sms_logs, payments, appointments, customers, staff_breaks, staff_availability, staff, holidays CASCADE");
        jdbc.update("UPDATE business_hours SET open_time='10:00', close_time='20:00', closed=false WHERE day_of_week IN (1,2,4,5)");
        jdbc.update("UPDATE salon_settings SET setting_value='true' WHERE setting_key IN ('sms.enabled','notify.admin.enabled')");
        jdbc.update("UPDATE salon_settings SET setting_value='' WHERE setting_key='notify.admin.phone'");
        jdbc.update("UPDATE salon_settings SET setting_value='24' WHERE setting_key='cancellation.min_hours_before'");
        jdbc.update("UPDATE services SET price=NULL");
        jdbc.update("UPDATE services SET price=40.00 WHERE name='Hair Cut'");
        ((MockSmsService) sms).clear();
        pricedService = jdbc.queryForObject("SELECT id FROM services WHERE name = 'Hair Cut'", UUID.class);
        unpricedService = jdbc.queryForObject("SELECT id FROM services WHERE name = 'Hair Spa'", UUID.class);
        List<TimeWindowDto> hours = new ArrayList<>();
        for (int d : new int[]{1, 2, 4, 5}) hours.add(new TimeWindowDto(d, LocalTime.of(10, 0), LocalTime.of(20, 0)));
        staffId = staffService.create(new StaffRequest("Payment Test Stylist", null, null, true, hours, List.of())).id();
        LocalDate d = LocalDate.now(CHI).plusDays(3);
        while (d.getDayOfWeek() != DayOfWeek.MONDAY) d = d.plusDays(1);
        monday = d;
        var res = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"it-admin@kahvi.test\",\"password\":\"Integration-Test-Pass-1\"}")).andExpect(status().isOk()).andReturn();
        token = "Bearer " + json.readTree(res.getResponse().getContentAsString()).get("token").asText();
    }

    private JsonNode body(MvcResult r) throws Exception { return json.readTree(r.getResponse().getContentAsString()); }

    private MvcResult book(UUID service, String phone, int slotIndex, String paymentMethod) throws Exception {
        JsonNode slots = body(mvc.perform(get("/api/appointments/availability").param("serviceId", service.toString())
                .param("staffId", staffId.toString()).param("date", monday.toString())).andReturn()).get("slots");
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("serviceId", service); m.put("staffId", staffId); m.put("startsAt", slots.get(slotIndex).get("startsAt").asText());
        m.put("fullName", "Pat Payer"); m.put("email", "pat@example.com"); m.put("phone", phone); m.put("smsConsent", false);
        if (paymentMethod != null) m.put("paymentMethod", paymentMethod);
        return mvc.perform(post("/api/appointments").contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(m))).andReturn();
    }

    private JsonNode adminAppointment(String ref) throws Exception {
        return body(mvc.perform(get("/api/admin/appointments").param("q", ref).header("Authorization", token)).andReturn()).get("content").get(0);
    }

    private JsonNode adminFeed() throws Exception {
        return body(mvc.perform(get("/api/admin/notifications").header("Authorization", token)).andReturn());
    }

    private BigDecimalHolder revenue() throws Exception {
        return new BigDecimalHolder(body(mvc.perform(get("/api/admin/dashboard/summary").header("Authorization", token)).andReturn()).get("revenue").decimalValue());
    }

    record BigDecimalHolder(java.math.BigDecimal value) { }

    // ----------------------------------------------------------------------------- tests
    @Test
    void payAtSalonIsTheDefaultAndNothingIsCharged() throws Exception {
        JsonNode a = body(book(pricedService, "6305550201", 0, null));
        assertThat(a.get("paymentMethod").asText()).isEqualTo("PAY_AT_SALON");
        assertThat(a.get("paymentStatus").asText()).isEqualTo("UNPAID");
        // after booking, the customer may still choose to pay online (needs the booking phone); nothing is charged before that
        String ref = a.get("referenceNumber").asText();
        mvc.perform(post("/api/appointments/" + ref + "/checkout").contentType(MediaType.APPLICATION_JSON).content("{\"phone\":\"6305559999\"}"))
                .andExpect(status().isNotFound());
        String url = body(mvc.perform(post("/api/appointments/" + ref + "/checkout").contentType(MediaType.APPLICATION_JSON)
                .content("{\"phone\":\"6305550201\"}")).andExpect(status().isOk()).andReturn()).get("url").asText();
        String session = url.substring(url.indexOf("session=") + 8);
        mvc.perform(post("/api/payments/mock/complete").contentType(MediaType.APPLICATION_JSON)
                .content("{\"reference\":\"" + ref + "\",\"session\":\"" + session + "\"}")).andExpect(status().isOk());
        JsonNode paid = adminAppointment(ref);
        assertThat(paid.get("paymentStatus").asText()).isEqualTo("PAID");
        assertThat(paid.get("paymentMethod").asText()).isEqualTo("ONLINE_CARD");
    }

    @Test
    void onlineCardFlow_checkout_payment_adminSeesMethodAndRevenue() throws Exception {
        JsonNode a = body(book(pricedService, "6305550202", 0, "ONLINE_CARD"));
        String ref = a.get("referenceNumber").asText();
        assertThat(a.get("paymentMethod").asText()).isEqualTo("ONLINE_CARD");
        assertThat(a.get("paymentStatus").asText()).isEqualTo("UNPAID");
        assertThat(a.get("estimatedPrice").decimalValue()).isEqualByComparingTo("40.00");

        // wrong phone cannot start (or probe) a checkout
        mvc.perform(post("/api/appointments/" + ref + "/checkout").contentType(MediaType.APPLICATION_JSON).content("{\"phone\":\"6305559999\"}"))
                .andExpect(status().isNotFound());

        String url = body(mvc.perform(post("/api/appointments/" + ref + "/checkout").contentType(MediaType.APPLICATION_JSON)
                .content("{\"phone\":\"6305550202\"}")).andExpect(status().isOk()).andReturn()).get("url").asText();
        assertThat(url).contains("/pay/mock?ref=" + ref).contains("session=mock_");
        String session = url.substring(url.indexOf("session=") + 8);

        assertThat(revenue().value()).isEqualByComparingTo("0");   // nothing counts until paid
        // a wrong session id cannot complete the payment
        mvc.perform(post("/api/payments/mock/complete").contentType(MediaType.APPLICATION_JSON)
                .content("{\"reference\":\"" + ref + "\",\"session\":\"mock_wrong\"}")).andExpect(status().isNotFound());

        mvc.perform(post("/api/payments/mock/complete").contentType(MediaType.APPLICATION_JSON)
                .content("{\"reference\":\"" + ref + "\",\"session\":\"" + session + "\"}")).andExpect(status().isOk());
        // replay is harmless
        mvc.perform(post("/api/payments/mock/complete").contentType(MediaType.APPLICATION_JSON)
                .content("{\"reference\":\"" + ref + "\",\"session\":\"" + session + "\"}")).andExpect(status().isOk());

        assertThat(jdbc.queryForObject("SELECT count(*) FROM payments", Integer.class)).isEqualTo(1);
        JsonNode admin = adminAppointment(ref);
        assertThat(admin.get("paymentMethod").asText()).isEqualTo("ONLINE_CARD");
        assertThat(admin.get("paymentStatus").asText()).isEqualTo("PAID");
        assertThat(admin.get("paidVia").asText()).isEqualTo("ONLINE_CARD");
        assertThat(admin.get("amountPaid").decimalValue()).isEqualByComparingTo("40.00");
        assertThat(revenue().value()).isEqualByComparingTo("40.00");
        assertThat(adminFeed().toString()).contains("PAYMENT_RECEIVED").contains("Payment received " + ref);
    }

    @Test
    void customerCancellationShowsOnAdminAlertsAndFlagsRefundDueForPaidOnlineBookings() throws Exception {
        JsonNode a = body(book(pricedService, "6305550203", 0, "ONLINE_CARD"));
        String ref = a.get("referenceNumber").asText();
        String url = body(mvc.perform(post("/api/appointments/" + ref + "/checkout").contentType(MediaType.APPLICATION_JSON)
                .content("{\"phone\":\"6305550203\"}")).andReturn()).get("url").asText();
        mvc.perform(post("/api/payments/mock/complete").contentType(MediaType.APPLICATION_JSON)
                .content("{\"reference\":\"" + ref + "\",\"session\":\"" + url.substring(url.indexOf("session=") + 8) + "\"}")).andExpect(status().isOk());

        // customer cancels on the public site
        JsonNode cancelled = body(mvc.perform(post("/api/appointments/" + ref + "/cancel").contentType(MediaType.APPLICATION_JSON)
                .content("{\"phone\":\"6305550203\",\"reason\":\"plans changed\"}")).andExpect(status().isOk()).andReturn());
        assertThat(cancelled.get("status").asText()).isEqualTo("CANCELLED");

        // ...which the admin sees immediately: status, who cancelled, refund due, and an alert
        JsonNode admin = adminAppointment(ref);
        assertThat(admin.get("status").asText()).isEqualTo("CANCELLED");
        assertThat(admin.get("cancelledBy").asText()).isEqualTo("CUSTOMER");
        assertThat(admin.get("cancelReason").asText()).isEqualTo("plans changed");
        assertThat(admin.get("paymentStatus").asText()).isEqualTo("REFUND_DUE");
        assertThat(adminFeed().toString()).contains("CUSTOMER_CANCELLED").contains("REFUND DUE");
        assertThat(revenue().value()).isEqualByComparingTo("40.00");   // still held until the refund is done

        // owner refunds in Stripe, then marks it refunded here
        String id = admin.get("id").asText();
        mvc.perform(put("/api/admin/appointments/" + id + "/mark-refunded").header("Authorization", token)).andExpect(status().isOk());
        assertThat(adminAppointment(ref).get("paymentStatus").asText()).isEqualTo("REFUNDED");
        assertThat(revenue().value()).isEqualByComparingTo("0");   // refunded money no longer counts as revenue
        mvc.perform(put("/api/admin/appointments/" + id + "/mark-refunded").header("Authorization", token)).andExpect(status().isUnprocessableEntity());
    }

    @Test
    void cancellingAnUnpaidBookingAlertsTheOwnerWithoutARefund() throws Exception {
        String ref = body(book(pricedService, "6305550204", 0, null)).get("referenceNumber").asText();
        mvc.perform(post("/api/appointments/" + ref + "/cancel").contentType(MediaType.APPLICATION_JSON).content("{\"phone\":\"6305550204\"}")).andExpect(status().isOk());
        assertThat(adminAppointment(ref).get("cancelledBy").asText()).isEqualTo("CUSTOMER");
        assertThat(adminAppointment(ref).get("paymentStatus").asText()).isEqualTo("UNPAID");
        assertThat(adminFeed().toString()).contains("CUSTOMER_CANCELLED").doesNotContain("REFUND DUE");
    }

    @Test
    void aCancellationInsideThePolicyWindowIsRefusedButTheSalonIsAlertedOnce() throws Exception {
        String ref = body(book(pricedService, "6305550213", 0, null)).get("referenceNumber").asText();
        jdbc.update("UPDATE salon_settings SET setting_value='9999' WHERE setting_key='cancellation.min_hours_before'");   // every booking is now "too late"

        for (int i = 0; i < 2; i++) {
            MvcResult r = mvc.perform(post("/api/appointments/" + ref + "/cancel").contentType(MediaType.APPLICATION_JSON).content("{\"phone\":\"6305550213\"}")).andReturn();
            assertThat(r.getResponse().getStatus()).isEqualTo(422);
            assertThat(r.getResponse().getContentAsString()).contains("let the salon know");
        }
        assertThat(adminAppointment(ref).get("status").asText()).isEqualTo("PENDING");   // not cancelled
        JsonNode feed = adminFeed();
        assertThat(feed.toString()).contains("CANCEL_REQUEST").contains("Cancellation REQUESTED " + ref);
        assertThat(feed.get("unreadCount").asInt()).isEqualTo(2);   // the new booking + ONE cancellation request (repeat attempts do not spam)
    }

    @Test
    void customerSeesWhoCancelledAndWhenItChanged() throws Exception {
        String ref = body(book(pricedService, "6305550214", 0, null)).get("referenceNumber").asText();
        String id = adminAppointment(ref).get("id").asText();
        mvc.perform(put("/api/admin/appointments/" + id + "/cancel").header("Authorization", token).contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"stylist unavailable\"}")).andExpect(status().isOk());
        JsonNode view = body(mvc.perform(get("/api/appointments/" + ref).param("phone", "6305550214")).andExpect(status().isOk()).andReturn());
        assertThat(view.get("status").asText()).isEqualTo("CANCELLED");
        assertThat(view.get("cancelledBy").asText()).isEqualTo("ADMIN");   // the customer page can say "the salon cancelled"
        assertThat(view.get("updatedAt").isNull()).isFalse();
    }

    @Test
    void onlinePaymentIsRefusedForUnpricedServices() throws Exception {
        MvcResult r = book(unpricedService, "6305550205", 0, "ONLINE_CARD");
        assertThat(r.getResponse().getStatus()).isEqualTo(422);
        assertThat(r.getResponse().getContentAsString()).contains("no listed price");
    }

    @Test
    void abandonedOnlineCheckoutsReleaseTheSlotAfterTheHoldWindow() throws Exception {
        JsonNode held = body(book(pricedService, "6305550206", 0, "ONLINE_CARD"));
        String ref = held.get("referenceNumber").asText();
        String heldSlot = held.get("startsAt").asText();   // this slot is taken while the payment window is open
        assertThat(book(pricedService, "6305550207", 0, null).getResponse().getStatus()).isEqualTo(201); // next free slot, not the held one

        assertThat(paymentService.expireStaleHolds()).isZero();   // too fresh
        jdbc.update("UPDATE appointments SET created_at = now() - interval '2 hours' WHERE reference_number = ?", ref);
        assertThat(paymentService.expireStaleHolds()).isEqualTo(1);

        JsonNode admin = adminAppointment(ref);
        assertThat(admin.get("status").asText()).isEqualTo("CANCELLED");
        assertThat(admin.get("cancelledBy").asText()).isEqualTo("SYSTEM");
        // the held slot is bookable again
        JsonNode after = body(mvc.perform(get("/api/appointments/availability").param("serviceId", pricedService.toString())
                .param("staffId", staffId.toString()).param("date", monday.toString())).andReturn()).get("slots");
        List<String> starts = new ArrayList<>();
        after.forEach(s -> starts.add(s.get("startsAt").asText()));
        assertThat(starts).contains(heldSlot);
    }

    @Test
    void inSalonPaymentRecordsTheMethodTheAdminChooses() throws Exception {
        String ref = body(book(pricedService, "6305550208", 0, null)).get("referenceNumber").asText();
        String id = adminAppointment(ref).get("id").asText();
        mvc.perform(put("/api/admin/appointments/" + id + "/complete").header("Authorization", token).contentType(MediaType.APPLICATION_JSON)
                .content("{\"amountPaid\": 40.00, \"method\": \"CARD\"}")).andExpect(status().isOk());
        JsonNode admin = adminAppointment(ref);
        assertThat(admin.get("paymentMethod").asText()).isEqualTo("PAY_AT_SALON");
        assertThat(admin.get("paymentStatus").asText()).isEqualTo("PAID");
        assertThat(admin.get("paidVia").asText()).isEqualTo("CARD");
        mvc.perform(put("/api/admin/appointments/" + id + "/complete").header("Authorization", token).contentType(MediaType.APPLICATION_JSON)
                .content("{\"amountPaid\": 1, \"method\": \"BITCOIN\"}")).andExpect(status().isBadRequest());
    }

    // ----------------------------------------------------------------------------- Stripe webhook signatures
    private static String sign(String payload, long ts, String secret) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        StringBuilder hex = new StringBuilder();
        for (byte b : mac.doFinal((ts + "." + payload).getBytes(StandardCharsets.UTF_8))) hex.append(String.format("%02x", b));
        return "t=" + ts + ",v1=" + hex;
    }

    private String sessionEvent(String type, String ref, String sessionId, long amount, String currency, String paymentStatus) {
        return "{\"id\":\"evt_test\",\"type\":\"" + type + "\",\"data\":{\"object\":{\"id\":\"" + sessionId + "\",\"payment_status\":\"" + paymentStatus
                + "\",\"amount_total\":" + amount + ",\"currency\":\"" + currency + "\",\"client_reference_id\":\"" + ref + "\",\"metadata\":{\"appointment_reference\":\"" + ref + "\"}}}}";
    }

    private MvcResult webhook(String payload, String signature) throws Exception {
        var req = post("/api/payments/stripe/webhook").contentType(MediaType.APPLICATION_JSON).content(payload);
        if (signature != null) req.header("Stripe-Signature", signature);
        return mvc.perform(req).andReturn();
    }

    @Test
    void stripeWebhookVerifiesSignaturesAndRecordsEachPaymentOnce() throws Exception {
        String ref = body(book(pricedService, "6305550209", 0, "ONLINE_CARD")).get("referenceNumber").asText();
        long now = Instant.now().getEpochSecond();
        String event = sessionEvent("checkout.session.completed", ref, "cs_test_123", 4000, "usd", "paid");

        assertThat(webhook(event, null).getResponse().getStatus()).isEqualTo(400);                                   // no signature
        assertThat(webhook(event, sign(event, now, "whsec_wrong")).getResponse().getStatus()).isEqualTo(400);          // forged
        assertThat(webhook(event, sign(event, now - 3600, WEBHOOK_SECRET)).getResponse().getStatus()).isEqualTo(400);  // replayed/old
        assertThat(webhook(event + " ", sign(event, now, WEBHOOK_SECRET)).getResponse().getStatus()).isEqualTo(400);    // tampered body
        assertThat(jdbc.queryForObject("SELECT count(*) FROM payments", Integer.class)).isZero();

        assertThat(webhook(event, sign(event, now, WEBHOOK_SECRET)).getResponse().getStatus()).isEqualTo(200);
        assertThat(webhook(event, sign(event, now, WEBHOOK_SECRET)).getResponse().getStatus()).isEqualTo(200);        // Stripe retry
        assertThat(jdbc.queryForObject("SELECT count(*) FROM payments", Integer.class)).isEqualTo(1);
        assertThat(adminAppointment(ref).get("paymentStatus").asText()).isEqualTo("PAID");
        assertThat(jdbc.queryForObject("SELECT provider_reference FROM payments", String.class)).isEqualTo("cs_test_123");
    }

    @Test
    void stripeEventsWithTheWrongAmountOrUnpaidStatusAreNeverMarkedPaid() throws Exception {
        String ref = body(book(pricedService, "6305550210", 0, "ONLINE_CARD")).get("referenceNumber").asText();
        long now = Instant.now().getEpochSecond();

        String cheap = sessionEvent("checkout.session.completed", ref, "cs_test_cheap", 100, "usd", "paid");   // $1 instead of $40
        assertThat(webhook(cheap, sign(cheap, now, WEBHOOK_SECRET)).getResponse().getStatus()).isEqualTo(200);
        String eur = sessionEvent("checkout.session.completed", ref, "cs_test_eur", 4000, "eur", "paid");
        assertThat(webhook(eur, sign(eur, now, WEBHOOK_SECRET)).getResponse().getStatus()).isEqualTo(200);
        String unpaid = sessionEvent("checkout.session.completed", ref, "cs_test_unpaid", 4000, "usd", "unpaid");
        assertThat(webhook(unpaid, sign(unpaid, now, WEBHOOK_SECRET)).getResponse().getStatus()).isEqualTo(200);

        assertThat(jdbc.queryForObject("SELECT count(*) FROM payments", Integer.class)).isZero();
        assertThat(adminAppointment(ref).get("paymentStatus").asText()).isEqualTo("UNPAID");
        assertThat(adminFeed().toString()).contains("PAYMENT_MISMATCH");
    }

    @Test
    void stripePaymentForACancelledBookingIsFlaggedForRefund() throws Exception {
        String ref = body(book(pricedService, "6305550211", 0, "ONLINE_CARD")).get("referenceNumber").asText();
        mvc.perform(post("/api/appointments/" + ref + "/cancel").contentType(MediaType.APPLICATION_JSON).content("{\"phone\":\"6305550211\"}")).andExpect(status().isOk());
        long now = Instant.now().getEpochSecond();
        String event = sessionEvent("checkout.session.completed", ref, "cs_test_late", 4000, "usd", "paid");
        assertThat(webhook(event, sign(event, now, WEBHOOK_SECRET)).getResponse().getStatus()).isEqualTo(200);
        assertThat(adminAppointment(ref).get("paymentStatus").asText()).isEqualTo("REFUND_DUE");
        assertThat(adminFeed().toString()).contains("REFUND_DUE");
    }

    @Test
    void stripeCheckoutExpiredEventReleasesTheHeldSlot() throws Exception {
        String ref = body(book(pricedService, "6305550212", 0, "ONLINE_CARD")).get("referenceNumber").asText();
        mvc.perform(post("/api/appointments/" + ref + "/checkout").contentType(MediaType.APPLICATION_JSON).content("{\"phone\":\"6305550212\"}")).andExpect(status().isOk());
        String session = jdbc.queryForObject("SELECT checkout_session_id FROM appointments WHERE reference_number=?", String.class, ref);
        long now = Instant.now().getEpochSecond();
        String event = sessionEvent("checkout.session.expired", ref, session, 4000, "usd", "unpaid");
        assertThat(webhook(event, sign(event, now, WEBHOOK_SECRET)).getResponse().getStatus()).isEqualTo(200);
        assertThat(adminAppointment(ref).get("status").asText()).isEqualTo("CANCELLED");
        assertThat(adminAppointment(ref).get("cancelledBy").asText()).isEqualTo("SYSTEM");
    }
}
