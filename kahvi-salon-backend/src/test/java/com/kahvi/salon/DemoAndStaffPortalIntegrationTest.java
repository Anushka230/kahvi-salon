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
class DemoAndStaffPortalIntegrationTest extends AbstractIntegrationTest {

    static final ZoneId CHI = ZoneId.of("America/Chicago");

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired JdbcTemplate jdbc;
    @Autowired StaffService staffService;

    UUID service, mine, other;
    LocalDate monday;

    @BeforeEach
    void setUp() {
        jdbc.execute("TRUNCATE admin_notifications, sms_logs, payments, appointments, customers, staff_breaks, staff_availability, staff, holidays CASCADE");
        jdbc.update("UPDATE business_hours SET open_time='10:00', close_time='20:00', closed=false WHERE day_of_week IN (1,2,4,5)");
        service = jdbc.queryForObject("SELECT id FROM services WHERE name = 'Hair Cut'", UUID.class);
        List<TimeWindowDto> hours = new ArrayList<>();
        for (int d : new int[]{1, 2, 4, 5}) hours.add(new TimeWindowDto(d, LocalTime.of(10, 0), LocalTime.of(20, 0)));
        mine = staffService.create(new StaffRequest("Linked Specialist", "Hair", null, true, hours, List.of())).id();
        other = staffService.create(new StaffRequest("Other Specialist", "Nails", null, true, hours, List.of())).id();
        jdbc.update("UPDATE users SET staff_id = ? WHERE email = 'staff@kahvi.demo'", mine);
        LocalDate d = LocalDate.now(CHI).plusDays(3);
        while (d.getDayOfWeek() != DayOfWeek.MONDAY) d = d.plusDays(1);
        monday = d;
    }

    private JsonNode body(MvcResult r) throws Exception { return json.readTree(r.getResponse().getContentAsString()); }

    private String login(String email, String password) throws Exception {
        MvcResult r = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("email", email, "password", password)))).andExpect(status().isOk()).andReturn();
        return "Bearer " + body(r).get("token").asText();
    }

    private void book(UUID staff, String phone, String name) throws Exception {
        JsonNode slots = body(mvc.perform(get("/api/appointments/availability").param("serviceId", service.toString())
                .param("staffId", staff.toString()).param("date", monday.toString())).andReturn()).get("slots");
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("serviceId", service); m.put("staffId", staff); m.put("startsAt", slots.get(0).get("startsAt").asText());
        m.put("fullName", name); m.put("email", name.toLowerCase().replace(' ', '.') + "@example.com"); m.put("phone", phone); m.put("smsConsent", false);
        mvc.perform(post("/api/appointments").contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(m))).andExpect(status().isCreated());
    }

    @Test
    void demoCredentialsArePublishedOnlyWhenEnabledAndEachRoleCanLogIn() throws Exception {
        JsonNode accounts = body(mvc.perform(get("/api/settings/public")).andReturn()).get("demoAccounts");
        assertThat(accounts).hasSize(2);   // admin + staff only; no customer card
        for (JsonNode a : accounts) {
            String token = login(a.get("email").asText(), a.get("password").asText());
            JsonNode me = body(mvc.perform(get("/api/auth/me").header("Authorization", token)).andReturn());
            assertThat(me.get("role").asText()).isEqualTo(a.get("role").asText());
        }
    }

    @Test
    void staffSeeOnlyTheirOwnAppointmentsAndCannotUseAdminEndpoints() throws Exception {
        book(mine, "6305550601", "Mine Customer");
        book(other, "6305550602", "Other Customer");
        String staff = login("staff@kahvi.demo", "Staff@Demo2026");

        JsonNode me = body(mvc.perform(get("/api/staff-portal/me").header("Authorization", staff)).andExpect(status().isOk()).andReturn());
        assertThat(me.get("linked").asBoolean()).isTrue();
        assertThat(me.get("fullName").asText()).isEqualTo("Linked Specialist");

        JsonNode day = body(mvc.perform(get("/api/staff-portal/day").param("date", monday.toString()).header("Authorization", staff)).andExpect(status().isOk()).andReturn());
        assertThat(day.get("rows")).hasSize(1);
        assertThat(day.get("rows").get(0).get("customerName").asText()).isEqualTo("Mine Customer");
        JsonNode summary = body(mvc.perform(get("/api/staff-portal/summary").header("Authorization", staff)).andReturn());
        assertThat(summary.get("upcomingBookings").asInt()).isEqualTo(1);

        mvc.perform(get("/api/admin/dashboard/summary").header("Authorization", staff)).andExpect(status().isForbidden());
        mvc.perform(get("/api/staff-portal/me")).andExpect(status().isUnauthorized());
        String customer = login("customer@kahvi.demo", "Customer@Demo2026");   // still seeded for tests, but not published
        mvc.perform(get("/api/staff-portal/me").header("Authorization", customer)).andExpect(status().isForbidden());
        String admin = login("admin@kahvi.demo", "Admin@Demo2026");
        mvc.perform(get("/api/admin/dashboard/summary").header("Authorization", admin)).andExpect(status().isOk());
    }
}
