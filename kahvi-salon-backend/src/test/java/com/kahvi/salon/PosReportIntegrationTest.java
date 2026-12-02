package com.kahvi.salon;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** The POS history reports: filters, totals, masking and access control, against a tiny known data set. */
class PosReportIntegrationTest extends AbstractIntegrationTest {

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired JdbcTemplate jdbc;

    String token;

    @BeforeEach
    void setUp() throws Exception {
        jdbc.execute("TRUNCATE pos_call_log, pos_service_line, pos_appointment_slot, pos_appointment_service, pos_appointment_stylist, "
                + "pos_appointment, pos_customer, pos_stylist_alias, pos_stylist, pos_import_batch RESTART IDENTITY CASCADE");
        jdbc.update("INSERT INTO pos_import_batch (source, file_name, file_sha256, rows_read, rows_loaded, rows_skipped) VALUES ('APPOINTMENTS','t.xlsx', repeat('a',64), 0, 0, 0)");
        jdbc.update("INSERT INTO pos_stylist (name) VALUES ('Ann'), ('Bea')");
        jdbc.update("INSERT INTO pos_customer (customer_key, full_name, phone) VALUES ('P:6305551234','JANE DOE','6305551234'), ('N:WALK IN','WALK IN',NULL)");
        // March: #1 Close (Ann, 2 services, 10:30), #2 Cancel (Bea, 11:00), #3 Close (Ann+Bea, 1 service, 10:00). April: #4 Close (Ann).
        jdbc.update("INSERT INTO pos_appointment (id, customer_id, appt_date, start_time, slot_count, status, batch_id) VALUES "
                + "(1,1,'2024-03-05','10:30',2,'Close',1),(2,2,'2024-03-05','11:00',1,'Cancel',1),(3,1,'2024-03-06','10:00',1,'Close',1),(4,1,'2024-04-02','09:00',1,'Close',1)");
        jdbc.update("INSERT INTO pos_appointment_stylist VALUES (1,1),(2,2),(3,1),(3,2),(4,1)");
        jdbc.update("INSERT INTO pos_appointment_service VALUES (1,'Finish'),(1,'Color'),(2,'Finish'),(3,'Haircut'),(4,'Haircut')");
        jdbc.update("INSERT INTO pos_call_log (called_at, line, phone, caller_name, batch_id) VALUES ('2024-03-05 09:00','1','6305551234','JANE',1)");
        jdbc.update("INSERT INTO pos_call_log (called_at, line, phone, phone_label, batch_id) VALUES "
                + "('2024-03-05 09:05','1',NULL,'PRIVATE',1), ('2024-04-09 09:00','1','7085550000',NULL,1)");
        // POS service-line extract: two paid lines in March, plus a lunch placeholder with a token amount that must never count as revenue
        jdbc.update("INSERT INTO pos_service_line (natural_key, source, start_time, end_time, service_name, stylist_id, customer_name, phone, is_walkin, "
                + "is_blocked, status, invoice_id, pay_type, pay_amount, paid_at, created_at_pos, batch_id) VALUES "
                + "(repeat('1',64),'SERVICES_BY_STYLIST','09:00','09:30','Color',1,'JANE DOE','6305551234',false,false,'Close','INV1','VISA',41,'2024-03-05 12:00','2024-03-01 10:00',1),"
                + "(repeat('2',64),'SERVICES_BY_STYLIST','10:00','10:30','Haircut',2,'JANE DOE','6305551234',false,false,'Close','INV2','AMEX',30,'2024-03-06 15:00','2024-03-02 10:00',1),"
                + "(repeat('3',64),'SERVICES_BY_HOUR','11:00','11:30','Finish',1,'*** LUNCH ***',NULL,false,true,'Close','INV3','VISA',1,'2024-03-07 11:00','2024-03-02 10:00',1),"
                // the sheets repeat an invoice's total on every service line: INV1 again for a second service must not double the 41
                + "(repeat('4',64),'SERVICES_BY_HOUR','09:30','10:00','Finish',1,'JANE DOE','6305551234',false,false,'Close','INV1','VISA',41,'2024-03-05 12:00','2024-03-01 10:00',1)");
        var res = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"it-admin@kahvi.test\",\"password\":\"Integration-Test-Pass-1\"}")).andExpect(status().isOk()).andReturn();
        token = "Bearer " + json.readTree(res.getResponse().getContentAsString()).get("token").asText();
    }

    @AfterEach
    void cleanUp() {
        jdbc.execute("TRUNCATE pos_call_log, pos_service_line, pos_appointment_slot, pos_appointment_service, pos_appointment_stylist, "
                + "pos_appointment, pos_customer, pos_stylist_alias, pos_stylist, pos_import_batch RESTART IDENTITY CASCADE");
    }

    @Test
    void mainDashboardIncludesAppointmentsImportedFromThePos() throws Exception {
        // tiles: 4 imported appointments are all counted; revenue is untouched
        JsonNode summary = fetch("/api/admin/dashboard/summary");
        assertThat(summary.get("totalAppointments").asLong()).isGreaterThanOrEqualTo(4);
        assertThat(summary.get("completedAppointments").asLong()).isGreaterThanOrEqualTo(3);
        assertThat(summary.get("revenue").decimalValue()).isEqualByComparingTo("71");   // invoices INV1 (41, repeated on two lines) + INV2 (30); the lunch line is excluded

        // analytics for March 2024: #1 and #3 count as bookings, #2 is cancelled, revenue stays 0
        JsonNode o = fetch("/api/admin/dashboard/analytics?from=2024-03-01&to=2024-03-31");
        assertThat(o.get("kpis").get("bookings").asInt()).isEqualTo(2);
        assertThat(o.get("kpis").get("completed").asInt()).isEqualTo(2);
        assertThat(o.get("kpis").get("cancelled").asInt()).isEqualTo(1);
        assertThat(o.get("kpis").get("uniqueCustomers").asInt()).isEqualTo(1);
        assertThat(o.get("kpis").get("revenue").decimalValue()).isEqualByComparingTo("71");
        assertThat(o.get("kpis").get("payments").asInt()).isEqualTo(2);
        assertThat(o.get("paymentMethods").toString()).contains("VISA").contains("AMEX");
        assertThat(o.get("payments")).hasSize(2);
        assertThat(o.get("payments").get(0).get("reference").asText()).startsWith("POS-");
        assertThat(o.get("byHour").get(10).get("bookings").asInt()).isEqualTo(2);        // #1 at 10:30 and #3 at 10:00
        assertThat(o.get("staff").toString()).contains("Ann").contains("Bea");
        assertThat(o.get("services").toString()).contains("Imported by POS").contains("Haircut");

        // "All time": the whole imported history (2015 onward) in one call, same totals as the March slice (nothing else is recorded)
        JsonNode all = fetch("/api/admin/dashboard/analytics?from=2015-01-01&to=2026-12-01");
        assertThat(all.get("kpis").get("revenue").decimalValue()).isEqualByComparingTo("71");
        assertThat(all.get("kpis").get("bookings").asInt()).isEqualTo(3);   // #1, #3, #4 (the cancelled one is counted separately)
        assertThat(all.get("kpis").get("cancelled").asInt()).isEqualTo(1);

        // calendar and daily report for the same period
        JsonNode cal = fetch("/api/admin/dashboard/calendar?month=2024-03");
        assertThat(cal.get("days").get(4).get("total").asInt()).isEqualTo(1);             // 5 March: #1 counts, #2 is cancelled
        assertThat(cal.get("days").get(4).get("cancelled").asInt()).isEqualTo(1);
        JsonNode day = fetch("/api/admin/dashboard/daily?date=2024-03-05");
        assertThat(day.get("rows")).hasSize(2);
        assertThat(day.get("revenue").decimalValue()).isEqualByComparingTo("41");        // the 41 paid on 5 March
        assertThat(day.get("rows").get(0).get("reference").asText()).startsWith("POS-");
    }

    private JsonNode fetch(String url) throws Exception {
        MvcResult r = mvc.perform(get(url).header("Authorization", token)).andExpect(status().isOk()).andReturn();
        return json.readTree(r.getResponse().getContentAsString());
    }

    @Test
    void requiresAdmin() throws Exception {
        mvc.perform(get("/api/admin/pos/summary")).andExpect(status().isUnauthorized());
    }

    @Test
    void summaryHonoursMonthDayAndStylistFilters() throws Exception {
        JsonNode all = fetch("/api/admin/pos/summary");
        assertThat(all.get("totalAppointments").asInt()).isEqualTo(4);
        assertThat(all.get("totalCustomers").asInt()).isEqualTo(2);

        JsonNode march = fetch("/api/admin/pos/summary?month=2024-03");
        assertThat(march.get("totalAppointments").asInt()).isEqualTo(3);
        assertThat(march.get("completed").asInt()).isEqualTo(2);
        assertThat(march.get("cancelled").asInt()).isEqualTo(1);
        assertThat(march.get("servicesPerformed").asInt()).isEqualTo(3);   // #1 has 2, #3 has 1; the cancelled one is not counted
        assertThat(march.get("totalCalls").asInt()).isEqualTo(2);

        assertThat(fetch("/api/admin/pos/summary?date=2024-03-05").get("totalAppointments").asInt()).isEqualTo(2);
        assertThat(fetch("/api/admin/pos/summary?month=2024-03&stylistId=2").get("totalAppointments").asInt()).isEqualTo(2);   // #2 and #3
    }

    @Test
    void breakdownsAddUp() throws Exception {
        JsonNode stylists = fetch("/api/admin/pos/by-stylist?month=2024-03");
        assertThat(stylists).hasSize(2);
        assertThat(stylists.get(0).get("stylistName").asText()).isEqualTo("Ann");
        assertThat(stylists.get(0).get("appointments").asInt()).isEqualTo(2);   // #1 and #3 (shared appointments count for each stylist)

        JsonNode hours = fetch("/api/admin/pos/by-hour?month=2024-03");
        assertThat(hours).hasSize(2);                                           // 10:xx and 11:xx
        assertThat(hours.get(0).get("hour").asInt()).isEqualTo(10);
        assertThat(hours.get(0).get("appointments").asInt()).isEqualTo(2);

        JsonNode monthly = fetch("/api/admin/pos/report?granularity=MONTH");
        assertThat(monthly).hasSize(2);
        assertThat(monthly.get(0).get("period").asText()).isEqualTo("2024-03");
        assertThat(fetch("/api/admin/pos/report?granularity=DAY&month=2024-03")).hasSize(2);
        mvc.perform(get("/api/admin/pos/report?granularity=DAY").header("Authorization", token)).andExpect(status().isUnprocessableEntity());
        mvc.perform(get("/api/admin/pos/summary?month=2024-13").header("Authorization", token)).andExpect(status().isUnprocessableEntity());
    }

    @Test
    void phonesAreMaskedInListsAndFullInDetail() throws Exception {
        JsonNode appts = fetch("/api/admin/pos/appointments?q=jane");
        assertThat(appts.get("totalElements").asInt()).isEqualTo(3);
        assertThat(appts.get("content").get(0).get("phone").asText()).isEqualTo("***-***-1234");

        JsonNode custs = fetch("/api/admin/pos/customers?q=630555");
        assertThat(custs.get("totalElements").asInt()).isEqualTo(1);
        assertThat(custs.get("content").get(0).get("phone").asText()).doesNotContain("630");

        JsonNode detail = fetch("/api/admin/pos/customers/1");
        assertThat(detail.get("phone").asText()).isEqualTo("6305551234");
        assertThat(detail.get("appointments")).hasSize(3);
        assertThat(detail.get("totalCalls").asInt()).isEqualTo(1);

        JsonNode calls = fetch("/api/admin/pos/calls?month=2024-03");
        assertThat(calls.get("totalElements").asInt()).isEqualTo(2);
        assertThat(calls.toString()).contains("PRIVATE").doesNotContain("6305551234");
        assertThat(fetch("/api/admin/pos/calls/summary?month=2024-03").get("withoutNumber").asInt()).isEqualTo(1);
    }
}
