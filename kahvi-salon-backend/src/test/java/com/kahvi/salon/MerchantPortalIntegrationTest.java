package com.kahvi.salon;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.kahvi.salon.dto.BreakDto;
import com.kahvi.salon.dto.StaffRequest;
import com.kahvi.salon.dto.TimeWindowDto;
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

import java.time.*;
import java.util.*;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class MerchantPortalIntegrationTest extends AbstractIntegrationTest {

    static final ZoneId CHI = ZoneId.of("America/Chicago");

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired JdbcTemplate jdbc;
    @Autowired StaffService staffService;
    @Autowired SmsService sms;

    UUID serviceId;
    UUID staffId;
    LocalDate monday;
    String token;

    @BeforeEach
    void setUp() throws Exception {
        jdbc.execute("TRUNCATE admin_notifications, sms_logs, payments, appointments, customers, staff_breaks, staff_availability, staff, holidays CASCADE");
        jdbc.update("UPDATE business_hours SET open_time='10:00', close_time='20:00', closed=false WHERE day_of_week IN (1,2,4,5)");
        jdbc.update("UPDATE salon_settings SET setting_value='true' WHERE setting_key IN ('sms.enabled','notify.admin.enabled')");
        jdbc.update("UPDATE salon_settings SET setting_value='' WHERE setting_key='notify.admin.phone'");
        ((MockSmsService) sms).clear();
        serviceId = jdbc.queryForObject("SELECT id FROM services WHERE name = 'Men''s Haircut'", UUID.class);
        List<TimeWindowDto> hours = new ArrayList<>();
        List<BreakDto> breaks = new ArrayList<>();
        for (int d : new int[]{1, 2, 4, 5}) { hours.add(new TimeWindowDto(d, LocalTime.of(10, 0), LocalTime.of(20, 0))); }
        staffId = staffService.create(new StaffRequest("Merchant Test Stylist", null, null, true, hours, breaks)).id();
        LocalDate d = LocalDate.now(CHI).plusDays(3);
        while (d.getDayOfWeek() != DayOfWeek.MONDAY) d = d.plusDays(1);
        monday = d;
        var res = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"it-admin@kahvi.test\",\"password\":\"Integration-Test-Pass-1\"}")).andExpect(status().isOk()).andReturn();
        token = "Bearer " + json.readTree(res.getResponse().getContentAsString()).get("token").asText();
    }

    private JsonNode body(MvcResult r) throws Exception { return json.readTree(r.getResponse().getContentAsString()); }

    private JsonNode bookOne(String name, String phone, int slotIndex) throws Exception {
        JsonNode slots = body(mvc.perform(get("/api/appointments/availability").param("serviceId", serviceId.toString())
                .param("staffId", staffId.toString()).param("date", monday.toString())).andReturn()).get("slots");
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("serviceId", serviceId); m.put("staffId", staffId); m.put("startsAt", slots.get(slotIndex).get("startsAt").asText());
        m.put("fullName", name); m.put("email", "c@example.com"); m.put("phone", phone); m.put("smsConsent", true);
        MvcResult r = mvc.perform(post("/api/appointments").contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(m))).andReturn();
        assertThat(r.getResponse().getStatus()).isEqualTo(201);
        return body(r);
    }

    @Test
    void newBookingCreatesAnAdminNotificationAndTextsTheOwner() throws Exception {
        JsonNode saved = body(mvc.perform(put("/api/admin/settings/notifications").header("Authorization", token)
                .contentType(MediaType.APPLICATION_JSON).content("{\"enabled\":true,\"phone\":\"(630) 555-0100\"}")).andExpect(status().isOk()).andReturn());
        assertThat(saved.get("phone").asText()).isEqualTo("+16305550100");   // normalised

        String ref = bookOne("Jane Doe", "(630) 555-0142", 0).get("referenceNumber").asText();

        JsonNode feed = body(mvc.perform(get("/api/admin/notifications").header("Authorization", token)).andExpect(status().isOk()).andReturn());
        assertThat(feed.get("unreadCount").asInt()).isEqualTo(1);
        assertThat(feed.get("items").get(0).get("message").asText()).contains(ref).contains("Jane Doe").contains("Men's Haircut");
        assertThat(feed.get("items").get(0).get("referenceNumber").asText()).isEqualTo(ref);

        // the owner got an SMS at the configured number, logged as ADMIN_NEW_BOOKING
        assertThat(((MockSmsService) sms).getSent()).anyMatch(s -> s.to().equals("+16305550100") && s.body().startsWith("New booking " + ref));
        assertThat(jdbc.queryForObject("SELECT status FROM sms_logs WHERE message_type='ADMIN_NEW_BOOKING'", String.class)).isEqualTo("SENT");

        mvc.perform(put("/api/admin/notifications/read-all").header("Authorization", token)).andExpect(status().isNoContent());
        assertThat(body(mvc.perform(get("/api/admin/notifications").header("Authorization", token)).andReturn()).get("unreadCount").asInt()).isZero();
    }

    @Test
    void withoutAPhoneConfiguredTheDashboardStillGetsTheAlertButNoSmsIsSentToTheOwner() throws Exception {
        bookOne("Sam Smith", "6305550143", 0);
        assertThat(body(mvc.perform(get("/api/admin/notifications").header("Authorization", token)).andReturn()).get("unreadCount").asInt()).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM sms_logs WHERE message_type='ADMIN_NEW_BOOKING'", Integer.class)).isZero();
    }

    @Test
    void invalidOwnerPhoneIsRejectedAndNotificationsRequireAdmin() throws Exception {
        mvc.perform(put("/api/admin/settings/notifications").header("Authorization", token).contentType(MediaType.APPLICATION_JSON)
                .content("{\"enabled\":true,\"phone\":\"123\"}")).andExpect(status().isUnprocessableEntity());
        mvc.perform(get("/api/admin/notifications")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/admin/customers")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/admin/customers/export")).andExpect(status().isUnauthorized());
    }

    @Test
    void customersAreStoredSearchableWithHistoryNotesAndSafeCsvExport() throws Exception {
        bookOne("Jane Doe", "(630) 555-0142", 0);
        bookOne("=HYPERLINK(\"http://evil\")", "(630) 555-0199", 4);

        JsonNode list = body(mvc.perform(get("/api/admin/customers").header("Authorization", token)).andExpect(status().isOk()).andReturn());
        assertThat(list.get("totalElements").asInt()).isEqualTo(2);
        JsonNode jane = body(mvc.perform(get("/api/admin/customers").param("q", "0142").header("Authorization", token)).andReturn()).get("content").get(0);
        assertThat(jane.get("fullName").asText()).isEqualTo("Jane Doe");
        assertThat(jane.get("appointmentCount").asInt()).isEqualTo(1);
        assertThat(jane.get("smsConsent").asBoolean()).isTrue();

        String id = jane.get("id").asText();
        JsonNode detail = body(mvc.perform(put("/api/admin/customers/" + id + "/notes").header("Authorization", token)
                .contentType(MediaType.APPLICATION_JSON).content("{\"notes\":\"Prefers morning slots\"}")).andExpect(status().isOk()).andReturn());
        assertThat(detail.get("notes").asText()).isEqualTo("Prefers morning slots");
        assertThat(detail.get("appointments")).hasSize(1);
        assertThat(detail.get("appointments").get(0).get("serviceName").asText()).isEqualTo("Men's Haircut");

        String csv = mvc.perform(get("/api/admin/customers/export").header("Authorization", token)).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(csv).contains("Name,Email,Phone,SMS consent").contains("Jane Doe").contains("+16305550142").contains("Prefers morning slots");
        assertThat(csv).doesNotContain(",=HYPERLINK").doesNotContain("\n=HYPERLINK");   // formula neutralised
        assertThat(csv).contains("'=HYPERLINK");
    }
}
