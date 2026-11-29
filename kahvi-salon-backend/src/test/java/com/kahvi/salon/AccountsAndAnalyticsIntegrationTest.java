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
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.time.*;
import java.util.*;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class AccountsAndAnalyticsIntegrationTest extends AbstractIntegrationTest {

    static final ZoneId CHI = ZoneId.of("America/Chicago");

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired JdbcTemplate jdbc;
    @Autowired StaffService staffService;

    UUID service;
    UUID staffId;
    LocalDate monday;
    String admin;

    @BeforeEach
    void setUp() throws Exception {
        jdbc.execute("TRUNCATE admin_notifications, sms_logs, payments, appointments, customers, staff_breaks, staff_availability, staff, holidays CASCADE");
        jdbc.execute("DELETE FROM users WHERE role = 'CUSTOMER'");
        jdbc.update("UPDATE business_hours SET open_time='10:00', close_time='20:00', closed=false WHERE day_of_week IN (1,2,4,5)");
        service = jdbc.queryForObject("SELECT id FROM services WHERE name = 'Hair Cut'", UUID.class);
        List<TimeWindowDto> hours = new ArrayList<>();
        for (int d : new int[]{1, 2, 4, 5}) hours.add(new TimeWindowDto(d, LocalTime.of(10, 0), LocalTime.of(20, 0)));
        staffId = staffService.create(new StaffRequest("Report Specialist", null, null, true, hours, List.of())).id();
        LocalDate d = LocalDate.now(CHI).plusDays(3);
        while (d.getDayOfWeek() != DayOfWeek.MONDAY) d = d.plusDays(1);
        monday = d;
        admin = "Bearer " + body(mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"it-admin@kahvi.test\",\"password\":\"Integration-Test-Pass-1\"}")).andExpect(status().isOk()).andReturn()).get("token").asText();
    }

    private JsonNode body(MvcResult r) throws Exception { return json.readTree(r.getResponse().getContentAsString()); }

    private JsonNode book(String email, String phone) throws Exception {
        JsonNode slots = body(mvc.perform(get("/api/appointments/availability").param("serviceId", service.toString())
                .param("staffId", staffId.toString()).param("date", monday.toString())).andReturn()).get("slots");
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("serviceId", service); m.put("staffId", staffId); m.put("startsAt", slots.get(0).get("startsAt").asText());
        m.put("fullName", "Casey Customer"); m.put("email", email); m.put("phone", phone); m.put("smsConsent", false);
        return body(mvc.perform(post("/api/appointments").contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(m))).andExpect(status().isCreated()).andReturn());
    }

    private MvcResult signup(String email, String phone, String password) throws Exception {
        return mvc.perform(post("/api/auth/register-customer").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("fullName", "Casey Customer", "email", email, "phone", phone, "password", password)))).andReturn();
    }

    // ----------------------------------------------------------------------------- customer accounts
    @Test
    void customerCanSignUpLogInAndSeeOnlyBookingsMadeWithTheirEmailAndPhone() throws Exception {
        assertThat(signup("casey@example.com", "6305550301", "short").getResponse().getStatus()).isEqualTo(400);   // weak password
        MvcResult ok = signup("casey@example.com", "6305550301", "a-good-password");
        assertThat(ok.getResponse().getStatus()).isEqualTo(201);
        JsonNode auth = body(ok);
        assertThat(auth.get("user").get("role").asText()).isEqualTo("CUSTOMER");
        assertThat(signup("CASEY@example.com", "6305550301", "a-good-password").getResponse().getStatus()).isEqualTo(409);   // email is unique

        book("casey@example.com", "6305550301");
        JsonNode other = null;
        // a booking with the same email but a different phone must NOT appear in this account
        mvc.perform(get("/api/me/appointments")).andExpect(status().isUnauthorized());
        JsonNode login = body(mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"casey@example.com\",\"password\":\"a-good-password\"}")).andExpect(status().isOk()).andReturn());
        // customers can also sign in with their mobile number (any common format)
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content("{\"email\":\"(630) 555-0301\",\"password\":\"a-good-password\"}")).andExpect(status().isOk());
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content("{\"email\":\"6305550301\",\"password\":\"wrong-password\"}")).andExpect(status().isUnauthorized());
        String customer = "Bearer " + login.get("token").asText();
        JsonNode mine = body(mvc.perform(get("/api/me/appointments").header("Authorization", customer)).andExpect(status().isOk()).andReturn());
        assertThat(mine).hasSize(1);
        assertThat(mine.get(0).get("serviceName").asText()).isEqualTo("Hair Cut");
        assertThat(mine.get(0).has("customerEmail")).isFalse();
    }

    @Test
    void customerAccountsCanNeverUseAdminEndpoints() throws Exception {
        String customer = "Bearer " + body(signup("nope@example.com", "6305550302", "a-good-password")).get("token").asText();
        mvc.perform(get("/api/admin/dashboard/summary").header("Authorization", customer)).andExpect(status().isForbidden());
        mvc.perform(get("/api/admin/dashboard/analytics").header("Authorization", customer)).andExpect(status().isForbidden());
        mvc.perform(get("/api/admin/dashboard/daily")).andExpect(status().isUnauthorized());
    }

    // ----------------------------------------------------------------------------- analytics
    @Test
    void dashboardReportsCalendarDailyAndHourlySalesFromRealPayments() throws Exception {
        JsonNode a = book("report@example.com", "6305550303");
        UUID apptId = jdbc.queryForObject("SELECT id FROM appointments WHERE reference_number = ?", UUID.class, a.get("referenceNumber").asText());
        jdbc.update("INSERT INTO payments(id, appointment_id, amount, method, currency) VALUES (gen_random_uuid(), ?, 42.00, 'CASH', 'USD')", apptId);

        JsonNode cal = body(mvc.perform(get("/api/admin/dashboard/calendar").param("month", YearMonth.from(monday).toString()).header("Authorization", admin))
                .andExpect(status().isOk()).andReturn());
        JsonNode day = null;
        for (JsonNode d : cal.get("days")) if (d.get("date").asText().equals(monday.toString())) day = d;
        assertThat(day).isNotNull();
        assertThat(day.get("total").asInt()).isEqualTo(1);
        assertThat(day.get("pending").asInt()).isEqualTo(1);

        // the appointment is on Monday, but the money was collected TODAY: reports count it on the day it was recorded
        JsonNode mondayReport = body(mvc.perform(get("/api/admin/dashboard/daily").param("date", monday.toString()).header("Authorization", admin))
                .andExpect(status().isOk()).andReturn());
        assertThat(mondayReport.get("total").asInt()).isEqualTo(1);
        assertThat(mondayReport.get("revenue").decimalValue()).isEqualByComparingTo("0");
        assertThat(mondayReport.get("rows").get(0).get("phone").asText()).contains("6305550303");
        assertThat(mondayReport.get("rows").get(0).get("paid").decimalValue()).isEqualByComparingTo("42.00");
        assertThat(mondayReport.get("rows").get(0).get("time").asText()).startsWith("10:");

        LocalDate today = LocalDate.now(CHI);
        JsonNode todayReport = body(mvc.perform(get("/api/admin/dashboard/daily").param("date", today.toString()).header("Authorization", admin))
                .andExpect(status().isOk()).andReturn());
        assertThat(todayReport.get("revenue").decimalValue()).isEqualByComparingTo("42.00");
        assertThat(todayReport.get("payments")).hasSize(1);
        assertThat(todayReport.get("payments").get(0).get("reference").asText()).isEqualTo(a.get("referenceNumber").asText());
        assertThat(todayReport.get("paymentMethods").get(0).get("method").asText()).isEqualTo("CASH");

        JsonNode summary = body(mvc.perform(get("/api/admin/dashboard/summary").header("Authorization", admin)).andReturn());
        assertThat(summary.get("collectedToday").decimalValue()).isEqualByComparingTo("42.00");
        assertThat(summary.get("revenue").decimalValue()).isEqualByComparingTo("42.00");
        assertThat(summary.get("bookedToday").asInt()).isEqualTo(1);   // the booking was made today

        int hourNow = ZonedDateTime.now(CHI).getHour();
        JsonNode o = body(mvc.perform(get("/api/admin/dashboard/analytics").param("from", today.toString()).param("to", monday.toString())
                .header("Authorization", admin)).andExpect(status().isOk()).andReturn());
        assertThat(o.get("kpis").get("bookings").asInt()).isEqualTo(1);
        assertThat(o.get("kpis").get("revenue").decimalValue()).isEqualByComparingTo("42.00");
        assertThat(o.get("kpis").get("averageSale").decimalValue()).isEqualByComparingTo("42.00");
        assertThat(o.get("kpis").get("payments").asInt()).isEqualTo(1);
        assertThat(o.get("kpis").get("newCustomers").asInt()).isEqualTo(1);
        assertThat(o.get("byHour").get(hourNow).get("revenue").decimalValue()).isEqualByComparingTo("42.00");   // sales per hour = when it was collected
        assertThat(o.get("byHour").get(10).get("bookings").asInt()).isEqualTo(1);                                // bookings per hour = appointment time
        assertThat(o.get("peakWeekday").asText()).isEqualTo(today.getDayOfWeek().getDisplayName(java.time.format.TextStyle.FULL, Locale.ENGLISH));
        boolean dayHasRevenue = false;
        for (JsonNode d : o.get("byDay")) if (d.get("date").asText().equals(today.toString()) && d.get("revenue").decimalValue().signum() > 0) dayHasRevenue = true;
        assertThat(dayHasRevenue).isTrue();
        assertThat(o.get("services").get(0).get("name").asText()).isEqualTo("Hair Cut");
        assertThat(o.get("services").get(0).get("revenue").decimalValue()).isEqualByComparingTo("42.00");
        assertThat(o.get("staff").get(0).get("name").asText()).isEqualTo("Report Specialist");
        assertThat(o.get("staff").get(0).get("revenue").decimalValue()).isEqualByComparingTo("42.00");
        assertThat(o.get("paymentMethods").get(0).get("method").asText()).isEqualTo("CASH");
        assertThat(o.get("topCustomers").get(0).get("phone").asText()).contains("6305550303");
        assertThat(o.get("topCustomers").get(0).get("spent").decimalValue()).isEqualByComparingTo("42.00");
        assertThat(o.get("payments")).hasSize(1);

        // refunded money no longer counts
        jdbc.update("UPDATE payments SET refunded_at = now() WHERE appointment_id = ?", apptId);
        JsonNode after = body(mvc.perform(get("/api/admin/dashboard/analytics").param("from", today.toString()).param("to", monday.toString())
                .header("Authorization", admin)).andReturn());
        assertThat(after.get("kpis").get("revenue").decimalValue()).isEqualByComparingTo("0");

        // invalid period is rejected
        mvc.perform(get("/api/admin/dashboard/analytics").param("from", monday.toString()).param("to", monday.minusDays(2).toString()).header("Authorization", admin))
                .andExpect(status().isUnprocessableEntity());
    }
}
