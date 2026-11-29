package com.kahvi.salon;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.kahvi.salon.dto.BreakDto;
import com.kahvi.salon.dto.StaffRequest;
import com.kahvi.salon.dto.TimeWindowDto;
import com.kahvi.salon.entity.SmsMessageType;
import com.kahvi.salon.service.NotificationService;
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
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class BookingFlowIntegrationTest extends AbstractIntegrationTest {

    static final ZoneId CHI = ZoneId.of("America/Chicago");

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired JdbcTemplate jdbc;
    @Autowired StaffService staffService;
    @Autowired SmsService sms;
    @Autowired NotificationService notifications;

    UUID serviceId;
    UUID staffA;
    UUID staffB;
    LocalDate monday;

    @BeforeEach
    void freshData() {
        jdbc.execute("TRUNCATE sms_logs, payments, appointments, customers, staff_breaks, staff_availability, staff, holidays CASCADE");
        jdbc.update("UPDATE salon_settings SET setting_value='60' WHERE setting_key='booking.max_advance_days'");
        jdbc.update("UPDATE salon_settings SET setting_value='2' WHERE setting_key='booking.min_notice_hours'");
        jdbc.update("UPDATE salon_settings SET setting_value='10' WHERE setting_key='booking.buffer_minutes'");
        jdbc.update("UPDATE salon_settings SET setting_value='15' WHERE setting_key='booking.slot_interval_minutes'");
        jdbc.update("UPDATE salon_settings SET setting_value='24' WHERE setting_key='cancellation.min_hours_before'");
        jdbc.update("UPDATE salon_settings SET setting_value='true' WHERE setting_key='sms.enabled'");
        jdbc.update("UPDATE business_hours SET open_time='10:00', close_time='20:00', closed=false WHERE day_of_week IN (1,2,4,5)");
        jdbc.update("UPDATE business_hours SET closed=true, open_time=NULL, close_time=NULL WHERE day_of_week IN (3,7)");
        jdbc.update("UPDATE services SET price=NULL");
        ((MockSmsService) sms).clear();

        serviceId = jdbc.queryForObject("SELECT id FROM services WHERE name = 'Hair Cut'", UUID.class);
        staffA = newStaff("Test Stylist A");
        staffB = newStaff("Test Stylist B");

        LocalDate d = LocalDate.now(CHI).plusDays(3);
        while (d.getDayOfWeek() != DayOfWeek.MONDAY) d = d.plusDays(1);
        monday = d;
    }

    private UUID newStaff(String name) {
        List<TimeWindowDto> hours = new ArrayList<>();
        List<BreakDto> breaks = new ArrayList<>();
        for (int day : new int[]{1, 2, 4, 5}) {
            hours.add(new TimeWindowDto(day, LocalTime.of(10, 0), LocalTime.of(20, 0)));
            breaks.add(new BreakDto(day, LocalTime.of(13, 0), LocalTime.of(14, 0), "Lunch"));
        }
        return staffService.create(new StaffRequest(name, null, null, true, hours, breaks)).id();
    }

    // ---- helpers
    private JsonNode body(MvcResult r) throws Exception { return json.readTree(r.getResponse().getContentAsString()); }

    private List<String> slots(UUID staff, LocalDate date) throws Exception {
        var req = get("/api/appointments/availability").param("serviceId", serviceId.toString()).param("date", date.toString());
        if (staff != null) req.param("staffId", staff.toString());
        JsonNode n = body(mvc.perform(req).andExpect(status().isOk()).andReturn());
        List<String> out = new ArrayList<>();
        n.get("slots").forEach(s -> out.add(s.get("startsAt").asText()));
        return out;
    }

    private MvcResult book(UUID staff, String startsAt, String phone, boolean consent) throws Exception {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("serviceId", serviceId);
        if (staff != null) m.put("staffId", staff);
        m.put("startsAt", startsAt);
        m.put("fullName", "Jane Doe");
        m.put("email", "jane@example.com");
        m.put("phone", phone);
        m.put("smsConsent", consent);
        return mvc.perform(post("/api/appointments").contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(m))).andReturn();
    }

    private String adminToken() throws Exception {
        var res = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"it-admin@kahvi.test\",\"password\":\"Integration-Test-Pass-1\"}")).andExpect(status().isOk()).andReturn();
        return body(res).get("token").asText();
    }

    // ---- tests
    @Test
    void fullFlow_publicBooking_adminConfirm_sms_lookup_complete_revenue() throws Exception {
        List<String> slots = slots(null, monday);
        assertThat(slots).isNotEmpty();
        assertThat(slots).noneMatch(s -> s.contains("T13:00") || s.contains("T13:15") || s.contains("T13:30"));   // lunch break respected

        MvcResult booked = book(null, slots.get(0), "(630) 555-0142", true);
        assertThat(booked.getResponse().getStatus()).isEqualTo(201);
        JsonNode appt = body(booked);
        String ref = appt.get("referenceNumber").asText();
        assertThat(ref).startsWith("KH-");
        assertThat(appt.get("status").asText()).isEqualTo("PENDING");
        assertThat(appt.get("estimatedPrice").isNull()).isTrue();   // unpriced service: no invented price

        // persisted + BOOKED SMS logged and sent through the mock provider
        assertThat(jdbc.queryForObject("SELECT count(*) FROM appointments WHERE reference_number=?", Integer.class, ref)).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT status FROM sms_logs WHERE message_type='BOOKED'", String.class)).isEqualTo("SENT");
        assertThat(((MockSmsService) sms).getSent()).hasSize(1);

        // secure lookup: needs reference + phone
        mvc.perform(get("/api/appointments/" + ref).param("phone", "6305550142")).andExpect(status().isOk());
        mvc.perform(get("/api/appointments/" + ref).param("phone", "6305559999")).andExpect(status().isNotFound());
        mvc.perform(get("/api/appointments/" + ref)).andExpect(status().isBadRequest());
        String lookupBody = mvc.perform(get("/api/appointments/" + ref).param("phone", "6305550142")).andReturn().getResponse().getContentAsString();
        assertThat(lookupBody).doesNotContain("jane@example.com").doesNotContain("5550142");

        // admin sees it and confirms it
        String token = "Bearer " + adminToken();
        JsonNode list = body(mvc.perform(get("/api/admin/appointments").param("q", "0142").header("Authorization", token))
                .andExpect(status().isOk()).andReturn());
        assertThat(list.get("totalElements").asInt()).isEqualTo(1);
        String id = list.get("content").get(0).get("id").asText();
        assertThat(list.get("content").get(0).get("customerPhone").asText()).isEqualTo("+16305550142");

        JsonNode confirmed = body(mvc.perform(put("/api/admin/appointments/" + id + "/confirm").header("Authorization", token))
                .andExpect(status().isOk()).andReturn());
        assertThat(confirmed.get("status").asText()).isEqualTo("CONFIRMED");
        assertThat(((MockSmsService) sms).getSent()).hasSize(2);
        assertThat(((MockSmsService) sms).getSent().get(1).body()).contains("is confirmed for").contains("We look forward to seeing you!");

        // invalid transition is refused
        mvc.perform(put("/api/admin/appointments/" + id + "/confirm").header("Authorization", token)).andExpect(status().isUnprocessableEntity());

        // revenue = only recorded payments
        JsonNode before = body(mvc.perform(get("/api/admin/dashboard/summary").header("Authorization", token)).andReturn());
        assertThat(before.get("revenue").decimalValue()).isEqualByComparingTo("0");
        mvc.perform(put("/api/admin/appointments/" + id + "/complete").header("Authorization", token)
                .contentType(MediaType.APPLICATION_JSON).content("{\"amountPaid\": 38.50}")).andExpect(status().isOk());
        JsonNode after = body(mvc.perform(get("/api/admin/dashboard/summary").header("Authorization", token)).andReturn());
        assertThat(after.get("revenue").decimalValue()).isEqualByComparingTo("38.50");
        assertThat(after.get("completedAppointments").asInt()).isEqualTo(1);
    }

    @Test
    void concurrentAttemptsOnTheSameSlotAndStylistProduceExactlyOneBooking() throws Exception {
        String slot = slots(staffA, monday).get(0);
        int threads = 16;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch go = new CountDownLatch(1);
        AtomicInteger created = new AtomicInteger();
        AtomicInteger conflicts = new AtomicInteger();
        List<Future<?>> futures = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            final int n = i;
            futures.add(pool.submit(() -> {
                go.await();
                int code = book(staffA, slot, "630555" + String.format("%04d", n), false).getResponse().getStatus();
                if (code == 201) created.incrementAndGet();
                else if (code == 409) conflicts.incrementAndGet();
                return code;
            }));
        }
        go.countDown();
        for (Future<?> f : futures) f.get(60, TimeUnit.SECONDS);
        pool.shutdown();

        assertThat(created.get()).isEqualTo(1);
        assertThat(conflicts.get()).isEqualTo(threads - 1);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM appointments WHERE staff_id=?", Integer.class, staffA)).isEqualTo(1);
    }

    @Test
    void anyAvailableStylistSpreadsConcurrentBookingsAcrossStylistsAndNeverOverbooks() throws Exception {
        String slot = slots(null, monday).get(0);
        int threads = 8;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch go = new CountDownLatch(1);
        AtomicInteger created = new AtomicInteger();
        List<Future<?>> futures = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            final int n = i;
            futures.add(pool.submit(() -> {
                go.await();
                if (book(null, slot, "630556" + String.format("%04d", n), false).getResponse().getStatus() == 201) created.incrementAndGet();
                return null;
            }));
        }
        go.countDown();
        for (Future<?> f : futures) f.get(60, TimeUnit.SECONDS);
        pool.shutdown();

        assertThat(created.get()).isEqualTo(2);   // two stylists => two simultaneous clients, no more
        assertThat(jdbc.queryForObject("SELECT count(DISTINCT staff_id) FROM appointments", Integer.class)).isEqualTo(2);
    }

    @Test
    void databaseExclusionConstraintIndependentlyRejectsOverlapsEvenWhenApplicationLogicIsBypassed() {
        UUID customer = UUID.randomUUID();
        jdbc.update("INSERT INTO customers (id, full_name, email, phone) VALUES (?, 'X', 'x@x.com', '+16305550000')", customer);
        String insert = "INSERT INTO appointments (reference_number, customer_id, service_id, staff_id, start_at, end_at, blocked_until, status, duration_minutes) " +
                "VALUES (?, ?, ?, ?, '2030-01-07 16:00+00', '2030-01-07 16:30+00', '2030-01-07 16:40+00', ?, 30)";
        jdbc.update(insert, "KH-AAAAAAAA", customer, serviceId, staffA, "CONFIRMED");
        org.junit.jupiter.api.Assertions.assertThrows(org.springframework.dao.DataIntegrityViolationException.class,
                () -> jdbc.update(insert.replace("16:00", "16:20").replace("16:30", "16:50").replace("16:40", "17:00"), "KH-BBBBBBBB", customer, serviceId, staffA, "PENDING"));
        // a cancelled appointment does not block, and a different stylist is unaffected
        jdbc.update(insert, "KH-CCCCCCCC", customer, serviceId, staffB, "PENDING");
    }

    @Test
    void closedDaysHolidaysAndPastDatesCannotBeBooked() throws Exception {
        String slot = slots(null, monday).get(0);

        LocalDate wednesday = monday.plusDays(2);
        JsonNode closed = body(mvc.perform(get("/api/appointments/availability").param("serviceId", serviceId.toString())
                .param("date", wednesday.toString())).andReturn());
        assertThat(closed.get("open").asBoolean()).isFalse();
        assertThat(closed.get("slots")).isEmpty();
        assertThat(book(null, wednesday.atTime(11, 0).atZone(CHI).toOffsetDateTime().toString(), "6305550101", false).getResponse().getStatus()).isEqualTo(422);

        jdbc.update("INSERT INTO holidays (holiday_date, name) VALUES (?, 'Test Holiday')", java.sql.Date.valueOf(monday));
        assertThat(slots(null, monday)).isEmpty();
        assertThat(book(null, slot, "6305550102", false).getResponse().getStatus()).isEqualTo(422);

        LocalDate past = LocalDate.now(CHI).minusDays(1);
        assertThat(body(mvc.perform(get("/api/appointments/availability").param("serviceId", serviceId.toString())
                .param("date", past.toString())).andReturn()).get("open").asBoolean()).isFalse();
        assertThat(book(null, past.atTime(11, 0).atZone(CHI).toOffsetDateTime().toString(), "6305550103", false).getResponse().getStatus()).isEqualTo(422);
    }

    @Test
    void aClientSuppliedTimeThatIsNotARealSlotIsRejected() throws Exception {
        // 10:07 is not on the 15-minute grid, so server-side re-validation must refuse it.
        String offGrid = monday.atTime(10, 7).atZone(CHI).toOffsetDateTime().toString();
        assertThat(book(staffA, offGrid, "6305550104", false).getResponse().getStatus()).isEqualTo(409);
    }

    @Test
    void validationErrorsAndClientSuppliedPricesAreHandledSafely() throws Exception {
        String slot = slots(staffA, monday).get(0);
        jdbc.update("UPDATE services SET price=42.00 WHERE id=?", serviceId);

        MvcResult bad = mvc.perform(post("/api/appointments").contentType(MediaType.APPLICATION_JSON).content(
                "{\"serviceId\":\"" + serviceId + "\",\"startsAt\":\"" + slot + "\",\"fullName\":\"\",\"email\":\"nope\",\"phone\":\"12\"}")).andReturn();
        assertThat(bad.getResponse().getStatus()).isEqualTo(400);
        JsonNode err = body(bad);
        assertThat(err.get("fieldErrors").has("email")).isTrue();
        assertThat(err.get("fieldErrors").has("phone")).isTrue();
        assertThat(err.get("fieldErrors").has("fullName")).isTrue();

        // extra, malicious fields are ignored; the price returned is the database price
        MvcResult ok = mvc.perform(post("/api/appointments").contentType(MediaType.APPLICATION_JSON).content(
                "{\"serviceId\":\"" + serviceId + "\",\"staffId\":\"" + staffA + "\",\"startsAt\":\"" + slot + "\",\"fullName\":\"A B\"," +
                "\"email\":\"a@b.com\",\"phone\":\"6305550105\",\"smsConsent\":false,\"price\":0.01,\"status\":\"COMPLETED\",\"durationMinutes\":1}")).andReturn();
        assertThat(ok.getResponse().getStatus()).isEqualTo(201);
        JsonNode a = body(ok);
        assertThat(a.get("estimatedPrice").decimalValue()).isEqualByComparingTo("42.00");
        assertThat(a.get("status").asText()).isEqualTo("PENDING");
        assertThat(a.get("durationMinutes").asInt()).isEqualTo(45);   // Hair Cut: duration comes from the database, not the client

        // no SMS consent => nothing sent, skip is logged
        assertThat(((MockSmsService) sms).getSent()).isEmpty();
        assertThat(jdbc.queryForObject("SELECT status FROM sms_logs", String.class)).isEqualTo("SKIPPED");
    }

    @Test
    void adminEndpointsRequireAValidAdminToken() throws Exception {
        mvc.perform(get("/api/admin/appointments")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/admin/appointments").header("Authorization", "Bearer garbage")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/admin/dashboard/summary")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/admin/services").contentType(MediaType.APPLICATION_JSON).content("{}")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON).content("{}")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"it-admin@kahvi.test\",\"password\":\"wrong-password\"}")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/admin/dashboard/summary").header("Authorization", "Bearer " + adminToken())).andExpect(status().isOk());
        // unmapped routes are denied by default
        mvc.perform(get("/api/does-not-exist")).andExpect(status().isUnauthorized());
    }

    @Test
    void adminRescheduleChecksAvailabilityKeepsTheSlotFreeAndNotifies() throws Exception {
        String token = "Bearer " + adminToken();
        List<String> slots = slots(staffA, monday);
        String first = slots.get(0);
        JsonNode a = body(book(staffA, first, "6305550106", true));
        JsonNode b = body(book(staffA, slots.get(slots.size() - 1), "6305550107", true));
        String idA = jdbc.queryForObject("SELECT id::text FROM appointments WHERE reference_number=?", String.class, a.get("referenceNumber").asText());

        // moving onto b's slot is a conflict
        mvc.perform(put("/api/admin/appointments/" + idA + "/reschedule").header("Authorization", token)
                .contentType(MediaType.APPLICATION_JSON).content("{\"startsAt\":\"" + b.get("startsAt").asText() + "\"}")).andExpect(status().isConflict());

        // moving a few slots later within free time works (its own old slot does not block itself)
        String target = slots.get(1);
        mvc.perform(put("/api/admin/appointments/" + idA + "/reschedule").header("Authorization", token)
                .contentType(MediaType.APPLICATION_JSON).content("{\"startsAt\":\"" + target + "\"}")).andExpect(status().isOk());
        assertThat(((MockSmsService) sms).getSent()).anyMatch(m -> m.body().contains("has been rescheduled"));

        // cancel frees the slot again
        mvc.perform(put("/api/admin/appointments/" + idA + "/cancel").header("Authorization", token)
                .contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"test\"}")).andExpect(status().isOk());
        assertThat(slots(staffA, monday)).contains(first);
        assertThat(((MockSmsService) sms).getSent()).anyMatch(m -> m.body().contains("has been cancelled"));
    }

    @Test
    void reminderJobSendsOncePerAppointmentEvenIfItRunsRepeatedly() throws Exception {
        // an appointment ~4h from now (inside the 5-hour reminder window), booked 3 days ago, confirmed
        UUID customer = UUID.randomUUID();
        jdbc.update("INSERT INTO customers (id, full_name, email, phone, sms_consent) VALUES (?, 'Remy Inder', 'r@x.com', '+16305550188', true)", customer);
        Instant start = Instant.now().plus(Duration.ofHours(4));
        jdbc.update("INSERT INTO appointments (reference_number, customer_id, service_id, staff_id, start_at, end_at, blocked_until, status, duration_minutes, sms_consent, created_at) " +
                        "VALUES ('KH-REMINDER', ?, ?, ?, ?, ?, ?, 'CONFIRMED', 30, true, now() - interval '3 days')",
                customer, serviceId, staffA, java.sql.Timestamp.from(start), java.sql.Timestamp.from(start.plusSeconds(1800)), java.sql.Timestamp.from(start.plusSeconds(2400)));

        notifications.sendDueReminders();
        notifications.sendDueReminders();
        notifications.sendDueReminders();

        assertThat(((MockSmsService) sms).getSent()).hasSize(1);
        assertThat(((MockSmsService) sms).getSent().get(0).body()).startsWith("Reminder:");
        assertThat(jdbc.queryForObject("SELECT count(*) FROM sms_logs WHERE message_type='REMINDER'", Integer.class)).isEqualTo(1);
    }

    @Test
    void failedSmsIsRetriedLaterAndEventuallySucceeds() throws Exception {
        ((MockSmsService) sms).failNextWith("temporary outage");
        book(staffA, slots(staffA, monday).get(0), "6305550190", true);
        assertThat(jdbc.queryForObject("SELECT status FROM sms_logs", String.class)).isEqualTo("FAILED");
        assertThat(jdbc.queryForObject("SELECT attempts FROM sms_logs", Integer.class)).isEqualTo(1);

        ((MockSmsService) sms).stopFailing();
        jdbc.update("UPDATE sms_logs SET next_retry_at = now() - interval '1 minute'");   // backoff elapsed
        assertThat(notifications.retryFailed()).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT status FROM sms_logs", String.class)).isEqualTo("SENT");
        assertThat(jdbc.queryForObject("SELECT attempts FROM sms_logs", Integer.class)).isEqualTo(2);
        assertThat(notifications.retryFailed()).isZero();
    }

    @Test
    void servicesApiHidesInactiveServicesAndAdminCannotDeleteServicesWithAppointments() throws Exception {
        String token = "Bearer " + adminToken();
        int before = body(mvc.perform(get("/api/services")).andReturn()).size();
        jdbc.update("UPDATE services SET active=false WHERE id=?", serviceId);
        assertThat(body(mvc.perform(get("/api/services")).andReturn()).size()).isEqualTo(before - 1);
        mvc.perform(get("/api/services/" + serviceId)).andExpect(status().isNotFound());
        jdbc.update("UPDATE services SET active=true WHERE id=?", serviceId);

        book(staffA, slots(staffA, monday).get(0), "6305550191", false);
        mvc.perform(delete("/api/admin/services/" + serviceId).header("Authorization", token)).andExpect(status().isConflict());
    }
}
