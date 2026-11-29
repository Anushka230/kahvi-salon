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

import java.time.*;
import java.util.*;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@TestPropertySource(properties = "app.demo-accounts.enabled=true")
class NotificationsAndBusySlotsIntegrationTest extends AbstractIntegrationTest {

    static final ZoneId CHI = ZoneId.of("America/Chicago");

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired JdbcTemplate jdbc;
    @Autowired StaffService staffService;

    UUID service, specialist;
    LocalDate monday;

    @BeforeEach
    void setUp() {
        jdbc.execute("TRUNCATE admin_notifications, sms_logs, payments, appointments, customers, staff_breaks, staff_availability, staff, holidays CASCADE");
        jdbc.update("UPDATE business_hours SET open_time='10:00', close_time='20:00', closed=false WHERE day_of_week IN (1,2,4,5)");
        service = jdbc.queryForObject("SELECT id FROM services WHERE name = 'Hair Cut'", UUID.class);
        List<TimeWindowDto> hours = new ArrayList<>();
        for (int d : new int[]{1, 2, 4, 5}) hours.add(new TimeWindowDto(d, LocalTime.of(10, 0), LocalTime.of(20, 0)));
        specialist = staffService.create(new StaffRequest("Only Specialist", "Hair", null, true, hours, List.of())).id();
        LocalDate d = LocalDate.now(CHI).plusDays(3);
        while (d.getDayOfWeek() != DayOfWeek.MONDAY) d = d.plusDays(1);
        monday = d;
    }

    private JsonNode body(MvcResult r) throws Exception { return json.readTree(r.getResponse().getContentAsString()); }

    private JsonNode slots() throws Exception {
        return body(mvc.perform(get("/api/appointments/availability").param("serviceId", service.toString())
                .param("staffId", specialist.toString()).param("date", monday.toString())).andExpect(status().isOk()).andReturn());
    }

    @Test
    void bookedTimesComeBackAsBusyAndCustomerGetsInAppNotifications() throws Exception {
        assertThat(slots().get("busy")).isEmpty();
        JsonNode before = slots().get("slots");
        String first = before.get(0).get("startsAt").asText();
        String firstLabel = before.get(0).get("label").asText();

        Map<String, Object> m = new LinkedHashMap<>();
        m.put("serviceId", service); m.put("staffId", specialist); m.put("startsAt", first);
        m.put("fullName", "Nina Notified"); m.put("email", "nina@example.com"); m.put("phone", "6305550777"); m.put("smsConsent", false);
        JsonNode appt = body(mvc.perform(post("/api/appointments").contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(m)))
                .andExpect(status().isCreated()).andReturn());

        // the taken time is now listed as busy and no longer offered
        JsonNode after = slots();
        boolean offered = false, busy = false;
        for (JsonNode s : after.get("slots")) if (s.get("label").asText().equals(firstLabel)) offered = true;
        for (JsonNode s : after.get("busy")) if (s.get("label").asText().equals(firstLabel)) busy = true;
        assertThat(offered).isFalse();
        assertThat(busy).isTrue();
        // trying to book it anyway is refused
        mvc.perform(post("/api/appointments").contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(
                Map.of("serviceId", service, "staffId", specialist, "startsAt", first, "fullName", "Other Person", "email", "o@example.com", "phone", "6305550778", "smsConsent", false))))
                .andExpect(status().isConflict());

        // the customer signs up with the same email + phone and sees "received", then "confirmed" after the salon confirms
        mvc.perform(post("/api/auth/register-customer").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("fullName", "Nina Notified", "email", "nina@example.com", "phone", "6305550777", "password", "Password123!"))))
                .andExpect(status().is2xxSuccessful());
        String token = "Bearer " + body(mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("email", "nina@example.com", "password", "Password123!")))).andReturn()).get("token").asText();
        JsonNode notes = body(mvc.perform(get("/api/me/notifications").header("Authorization", token)).andExpect(status().isOk()).andReturn());
        assertThat(notes).hasSize(1);
        assertThat(notes.get(0).get("type").asText()).isEqualTo("BOOKED");

        String admin = "Bearer " + body(mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("email", "admin@kahvi.demo", "password", "Admin@Demo2026")))).andReturn()).get("token").asText();
        mvc.perform(put("/api/admin/appointments/" + jdbc.queryForObject("SELECT id FROM appointments WHERE reference_number = ?", UUID.class, appt.get("referenceNumber").asText()) + "/confirm").header("Authorization", admin)).andExpect(status().isOk());
        notes = body(mvc.perform(get("/api/me/notifications").header("Authorization", token)).andReturn());
        assertThat(notes).hasSize(2);
        assertThat(notes.get(0).get("type").asText()).isEqualTo("CONFIRMED");   // newest first

        mvc.perform(get("/api/me/notifications")).andExpect(status().isUnauthorized());
    }

    @Test
    void reminderDefaultsToFiveHoursBefore() {
        assertThat(jdbc.queryForObject("SELECT setting_value FROM salon_settings WHERE setting_key='sms.reminder_hours'", String.class)).isEqualTo("5");
    }
}
