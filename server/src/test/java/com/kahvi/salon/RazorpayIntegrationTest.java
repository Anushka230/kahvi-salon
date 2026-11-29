package com.kahvi.salon;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.kahvi.salon.dto.StaffRequest;
import com.kahvi.salon.dto.TimeWindowDto;
import com.kahvi.salon.service.StaffService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;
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

/** Verifies the Razorpay signature handling (popup verify + webhook). Order creation itself calls Razorpay's API and needs real keys. */
@TestPropertySource(properties = {"razorpay.key-id=rzp_test_unit", "razorpay.key-secret=unit_test_secret", "razorpay.webhook-secret=unit_webhook_secret"})
class RazorpayIntegrationTest extends AbstractIntegrationTest {

    static final ZoneId CHI = ZoneId.of("America/Chicago");

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired JdbcTemplate jdbc;
    @Autowired StaffService staffService;

    UUID service;
    UUID staffId;
    String ref;

    @BeforeEach
    void setUp() throws Exception {
        jdbc.execute("TRUNCATE admin_notifications, sms_logs, payments, appointments, customers, staff_breaks, staff_availability, staff, holidays CASCADE");
        jdbc.update("UPDATE business_hours SET open_time='10:00', close_time='20:00', closed=false WHERE day_of_week IN (1,2,4,5)");
        jdbc.update("UPDATE services SET price=NULL");
        jdbc.update("UPDATE services SET price=40.00 WHERE name='Hair Cut'");
        service = jdbc.queryForObject("SELECT id FROM services WHERE name = 'Hair Cut'", UUID.class);
        List<TimeWindowDto> hours = new ArrayList<>();
        for (int d : new int[]{1, 2, 4, 5}) hours.add(new TimeWindowDto(d, LocalTime.of(10, 0), LocalTime.of(20, 0)));
        staffId = staffService.create(new StaffRequest("Razorpay Specialist", null, null, true, hours, List.of())).id();
        LocalDate d = LocalDate.now(CHI).plusDays(3);
        while (d.getDayOfWeek() != DayOfWeek.MONDAY) d = d.plusDays(1);
        JsonNode slots = json.readTree(mvc.perform(get("/api/appointments/availability").param("serviceId", service.toString())
                .param("staffId", staffId.toString()).param("date", d.toString())).andReturn().getResponse().getContentAsString()).get("slots");
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("serviceId", service); m.put("staffId", staffId); m.put("startsAt", slots.get(0).get("startsAt").asText());
        m.put("fullName", "Rita Razor"); m.put("email", "rita@example.com"); m.put("phone", "6305550401"); m.put("smsConsent", false); m.put("paymentMethod", "ONLINE_CARD");
        MvcResult r = mvc.perform(post("/api/appointments").contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(m))).andReturn();
        assertThat(r.getResponse().getStatus()).isEqualTo(201);
        ref = json.readTree(r.getResponse().getContentAsString()).get("referenceNumber").asText();
        jdbc.update("UPDATE appointments SET checkout_session_id = 'order_unit_1' WHERE reference_number = ?", ref);   // as if the order was created
    }

    static String hmac(String data, String secret) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        StringBuilder sb = new StringBuilder();
        for (byte b : mac.doFinal(data.getBytes(StandardCharsets.UTF_8))) sb.append(String.format("%02x", b));
        return sb.toString();
    }

    private String verifyBody(String order, String payment, String sig) {
        return "{\"reference\":\"" + ref + "\",\"orderId\":\"" + order + "\",\"paymentId\":\"" + payment + "\",\"signature\":\"" + sig + "\"}";
    }

    @Test
    void popupPaymentIsRecordedOnlyWithAValidSignatureAndOnlyOnce() throws Exception {
        mvc.perform(post("/api/payments/razorpay/verify").contentType(MediaType.APPLICATION_JSON).content(verifyBody("order_unit_1", "pay_1", "deadbeef")))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/payments/razorpay/verify").contentType(MediaType.APPLICATION_JSON)
                .content(verifyBody("order_other", "pay_1", hmac("order_other|pay_1", "unit_test_secret")))).andExpect(status().isNotFound());   // not this booking's order
        assertThat(jdbc.queryForObject("SELECT count(*) FROM payments", Integer.class)).isZero();

        String good = verifyBody("order_unit_1", "pay_1", hmac("order_unit_1|pay_1", "unit_test_secret"));
        mvc.perform(post("/api/payments/razorpay/verify").contentType(MediaType.APPLICATION_JSON).content(good)).andExpect(status().isOk());
        mvc.perform(post("/api/payments/razorpay/verify").contentType(MediaType.APPLICATION_JSON).content(good)).andExpect(status().isOk());   // replay
        assertThat(jdbc.queryForObject("SELECT count(*) FROM payments", Integer.class)).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT payment_status FROM appointments WHERE reference_number = ?", String.class, ref)).isEqualTo("PAID");
    }

    @Test
    void webhookRequiresAValidSignatureAndRecordsTheCapturedPayment() throws Exception {
        String payload = "{\"event\":\"payment.captured\",\"payload\":{\"payment\":{\"entity\":{\"id\":\"pay_wh_1\",\"order_id\":\"order_unit_1\",\"amount\":4000,\"currency\":\"USD\",\"notes\":{\"appointment_reference\":\"" + ref + "\"}}}}}";
        mvc.perform(post("/api/payments/razorpay/webhook").contentType(MediaType.APPLICATION_JSON).header("X-Razorpay-Signature", "bad").content(payload))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/payments/razorpay/webhook").contentType(MediaType.APPLICATION_JSON).header("X-Razorpay-Signature", hmac(payload, "unit_webhook_secret")).content(payload))
                .andExpect(status().isOk());
        assertThat(jdbc.queryForObject("SELECT count(*) FROM payments WHERE provider_reference = 'pay_wh_1'", Integer.class)).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT payment_status FROM appointments WHERE reference_number = ?", String.class, ref)).isEqualTo("PAID");
    }
}
