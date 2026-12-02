package com.kahvi.salon;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.CreationHelper;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.io.ByteArrayOutputStream;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Excel upload -> preview -> confirm, with small generated workbooks (no real customer data). */
class PosExcelImportIntegrationTest extends AbstractIntegrationTest {

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired JdbcTemplate jdbc;

    String token;

    private static final String TRUNCATE = "TRUNCATE pos_import_job, pos_call_log, pos_service_line, pos_appointment_slot, pos_appointment_service, "
            + "pos_appointment_stylist, pos_appointment, pos_customer, pos_stylist_alias, pos_stylist, pos_import_batch RESTART IDENTITY CASCADE";

    @BeforeEach
    void setUp() throws Exception {
        jdbc.execute(TRUNCATE);
        var res = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"it-admin@kahvi.test\",\"password\":\"Integration-Test-Pass-1\"}")).andExpect(status().isOk()).andReturn();
        token = "Bearer " + json.readTree(res.getResponse().getContentAsString()).get("token").asText();
    }

    @AfterEach
    void cleanUp() { jdbc.execute(TRUNCATE); }

    // ------------------------------------------------------------------------------------------ workbook helpers
    /** Builds an .xlsx. Values: String -> text cell, Number -> numeric, LocalDate -> date cell. */
    private static byte[] xlsx(String[] header, List<Object[]> rows) throws Exception {
        try (XSSFWorkbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sh = wb.createSheet("Sheet1");
            CreationHelper helper = wb.getCreationHelper();
            CellStyle dateStyle = wb.createCellStyle();
            dateStyle.setDataFormat(helper.createDataFormat().getFormat("yyyy-mm-dd"));
            Row h = sh.createRow(0);
            for (int i = 0; i < header.length; i++) h.createCell(i).setCellValue(header[i]);
            int r = 1;
            for (Object[] row : rows) {
                Row x = sh.createRow(r++);
                for (int i = 0; i < row.length; i++) {
                    Object v = row[i];
                    if (v == null) continue;
                    Cell c = x.createCell(i);
                    if (v instanceof Number n) c.setCellValue(n.doubleValue());
                    else if (v instanceof LocalDate d) { c.setCellValue(d); c.setCellStyle(dateStyle); }
                    else c.setCellValue(String.valueOf(v));
                }
            }
            wb.write(out);
            return out.toByteArray();
        }
    }

    private static List<Object[]> rows(Object[]... r) { return java.util.Arrays.asList(r); }

    private static final String[] APPT = {"AppointmentId", "Customer Name", "Phone", "Employee Name", "Status", "Date", "Time", "Services"};
    private static final String[] LINES = {"StartTime", "EndTime", "ServiceName", "StylistName", "CustomerName", "CellPhone", "IsWalkin", "AppointmentStatus",
            "InvoiceId", "PayType", "PayAmount", "TipAmount", "PayDate", "AptCreateDate"};
    private static final String[] CALLS = {"CustomerId", "Line", "TheDate", "Phone", "FullName", "TotalVisits", "LastVisit", "FirstName", "LastName", "CustAddress"};

    private JsonNode upload(String name, byte[] bytes) throws Exception {
        MvcResult r = mvc.perform(multipart("/api/admin/pos/import/preview").file(new MockMultipartFile("file", name, "application/octet-stream", bytes))
                .header("Authorization", token)).andExpect(status().isOk()).andReturn();
        return json.readTree(r.getResponse().getContentAsString());
    }

    private JsonNode confirm(String jobId) throws Exception {
        MvcResult r = mvc.perform(post("/api/admin/pos/import/" + jobId + "/confirm").header("Authorization", token)).andExpect(status().isOk()).andReturn();
        return json.readTree(r.getResponse().getContentAsString());
    }

    private long count(String table) { return jdbc.queryForObject("SELECT count(*) FROM " + table, Long.class); }

    // ------------------------------------------------------------------------------------------------- tests
    @Test
    void onlyAnAdminMayUpload() throws Exception {
        mvc.perform(multipart("/api/admin/pos/import/preview").file(new MockMultipartFile("file", "a.xlsx", "application/octet-stream", new byte[]{1, 2, 3}))).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/admin/pos/imports")).andExpect(status().isUnauthorized());
    }

    @Test
    void appointmentFileIsPreviewedWithoutWritingAndThenImportedOnce() throws Exception {
        LocalDate d = LocalDate.of(2024, 3, 5);
        List<Object[]> rows = rows(
                new Object[]{101, "JANE DOE", 6305551234L, "Ann", "Close", d, "10:30:00", "Color, Finish"},
                new Object[]{101, "JANE DOE", 6305551234L, "Ann", "Close", d, "11:00:00", "Color, Finish"},      // second slot of the same appointment
                new Object[]{102, "BOB ROE", null, "Bea, Ann", "Cancel", d, "12:00:00", "Haircut"},              // no phone; two stylists
                new Object[]{103, "BAD STATUS", 7085550000L, "Ann", "Maybe", d, "12:00:00", "Haircut"});         // rejected
        byte[] file = xlsx(APPT, rows);
        long liveAppointments = count("appointments"), livePayments = count("payments"), liveCustomers = count("customers");

        JsonNode p = upload("Kahvi Salon Appointment data .xlsx", file);
        assertThat(p.get("status").asText()).isEqualTo("READY");
        assertThat(p.get("source").asText()).isEqualTo("APPOINTMENTS");
        assertThat(p.get("rowsRead").asInt()).isEqualTo(4);
        assertThat(p.get("records").asInt()).isEqualTo(2);              // two appointments
        assertThat(p.get("rowsToImport").asInt()).isEqualTo(3);
        assertThat(p.get("failedRows").asInt()).isEqualTo(1);
        assertThat(p.get("dateFrom").asText()).isEqualTo("2024-03-05");
        assertThat(p.toString()).doesNotContain("6305551234");          // the preview never carries a full number
        assertThat(count("pos_appointment")).isZero();                  // preview wrote nothing

        JsonNode done = confirm(p.get("jobId").asText());
        assertThat(done.get("rowsLoaded").asInt()).isEqualTo(3);
        assertThat(count("pos_appointment")).isEqualTo(2);
        assertThat(count("pos_appointment_slot")).isEqualTo(3);
        assertThat(count("pos_appointment_stylist")).isEqualTo(3);
        assertThat(count("pos_customer")).isEqualTo(2);

        // live bookings, payments and customers are never touched
        assertThat(count("appointments")).isEqualTo(liveAppointments);
        assertThat(count("payments")).isEqualTo(livePayments);
        assertThat(count("customers")).isEqualTo(liveCustomers);

        // the same file again, then a newer export that repeats an appointment and adds one
        assertThat(upload("again.xlsx", file).get("status").asText()).isEqualTo("ALREADY_IMPORTED");
        List<Object[]> newer = rows(rows.get(0), new Object[]{104, "NEW PERSON", 7085550001L, "Bea", "Open", d.plusDays(1), "09:00:00", "Haircut"});
        JsonNode p2 = upload("newer.xlsx", xlsx(APPT, newer));
        assertThat(p2.get("status").asText()).isEqualTo("READY");
        assertThat(p2.get("newRecords").asInt()).isEqualTo(1);
        assertThat(p2.get("duplicateRows").asInt()).isEqualTo(1);
        confirm(p2.get("jobId").asText());
        assertThat(count("pos_appointment")).isEqualTo(3);

        // import history shows both runs with their counts
        JsonNode history = json.readTree(mvc.perform(get("/api/admin/pos/imports").header("Authorization", token)).andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        assertThat(history).hasSize(2);
        assertThat(history.get(0).get("status").asText()).isEqualTo("IMPORTED");
        assertThat(history.get(0).get("rowsDuplicate").asInt()).isEqualTo(1);
        assertThat(history.get(1).get("rowsFailed").asInt()).isEqualTo(1);
        assertThat(history.get(1).get("via").asText()).isEqualTo("UPLOAD");
    }

    @Test
    void serviceReportsAreDeduplicatedWithinAndAcrossFiles() throws Exception {
        LocalDateTime paid = LocalDateTime.of(2024, 3, 5, 12, 0);
        Object[] a = {"09:00:00", "09:30:00", "Color", "Ann", "JANE DOE", 6305551234L, 0, "Close", 24030501L, "VISA", 41, 0, "2024-03-05T12:00:00", "2024-03-01T10:00:00"};
        Object[] b = {"10:00:00", "10:30:00", "Haircut", "Bea", "JOE", null, 1, "Close", 24030502L, "CASH", 30, 5, "2024-03-05T13:00:00", "2024-03-02T10:00:00"};
        Object[] lunch = {"11:00:00", "11:30:00", "Finish", "Ann", "*** LUNCH ***", null, 0, "Close", 24030503L, "VISA", 1, null, "2024-03-05T11:00:00", "2024-03-02T10:00:00"};
        Object[] noDate = {"12:00:00", "12:30:00", "Cut", "Ann", "2CUTS", null, 0, "Close", 24030504L, "CASH", 25, null, null, "2024-03-02T10:00:00"};

        // by-stylist file: a, b, b again (identical row repeated), lunch, undated invoice
        JsonNode p = upload("KahviSalonServicesForDateByStylist.xlsx", xlsx(LINES, rows(a, b, b, lunch, noDate)));
        assertThat(p.get("source").asText()).isEqualTo("SERVICES_BY_STYLIST");
        assertThat(p.get("rowsRead").asInt()).isEqualTo(5);
        assertThat(p.get("duplicateRows").asInt()).isEqualTo(1);
        assertThat(p.get("rowsToImport").asInt()).isEqualTo(4);
        confirm(p.get("jobId").asText());
        assertThat(count("pos_service_line")).isEqualTo(4);
        assertThat(jdbc.queryForObject("SELECT coalesce(sum(pay_amount),0) FROM pos_service_line", java.math.BigDecimal.class)).isEqualByComparingTo("97");   // 41+30+1+25

        // by-hour file repeats lines a and b and adds one new line: only the new one is loaded
        Object[] c = {"15:00:00", "15:30:00", "Style", "Bea", "AMY", null, 0, "Close", 24030505L, "VISA", 60, 0, "2024-03-05T16:00:00", "2024-03-03T10:00:00"};
        JsonNode p2 = upload("KahviSalonServicesForDateByHour.xlsx", xlsx(LINES, rows(a, b, c)));
        assertThat(p2.get("source").asText()).isEqualTo("SERVICES_BY_HOUR");
        assertThat(p2.get("newRecords").asInt()).isEqualTo(1);
        assertThat(p2.get("duplicateRows").asInt()).isEqualTo(2);
        confirm(p2.get("jobId").asText());
        assertThat(count("pos_service_line")).isEqualTo(5);
        assertThat(count("pos_stylist")).isEqualTo(2);
        // placeholders stay flagged, the undated invoice is kept without a date
        assertThat(jdbc.queryForObject("SELECT count(*) FROM pos_service_line WHERE is_blocked", Long.class)).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM pos_service_line WHERE pay_amount IS NOT NULL AND paid_at IS NULL", Long.class)).isEqualTo(1);
    }

    @Test
    void callLogKeepsPrivateCallsAndSkipsRepeats() throws Exception {
        Object[] known = {5244, 1, "2026-09-26 16:42:36.273", "312-841-0074", "[V]WIRELESS CAL", 2, "2022-04-01 14:29:23.393", "AMER", null, "    "};
        Object[] priv = {null, 1, "2026-09-26 16:52:24.210", "PRIVATE", "[V]Not Availabl", null, null, null, null, ""};
        JsonNode p = upload("KahviSalonCallLog.xlsx", xlsx(CALLS, rows(known, priv, known)));
        assertThat(p.get("source").asText()).isEqualTo("CALL_LOG");
        assertThat(p.get("rowsRead").asInt()).isEqualTo(3);
        assertThat(p.get("rowsToImport").asInt()).isEqualTo(2);
        assertThat(p.get("duplicateRows").asInt()).isEqualTo(1);
        confirm(p.get("jobId").asText());
        assertThat(count("pos_call_log")).isEqualTo(2);
        assertThat(jdbc.queryForObject("SELECT phone_label FROM pos_call_log WHERE phone IS NULL", String.class)).isEqualTo("PRIVATE");
    }

    @Test
    void unrecognisedOrNonExcelFilesAreRejectedAndACancelledUploadCannotBeImported() throws Exception {
        JsonNode wrong = upload("random.xlsx", xlsx(new String[]{"Foo", "Bar"}, rows(new Object[]{"1", "2"})));
        assertThat(wrong.get("status").asText()).isEqualTo("INVALID");
        mvc.perform(multipart("/api/admin/pos/import/preview").file(new MockMultipartFile("file", "notes.txt", "text/plain", "hello".getBytes())).header("Authorization", token))
                .andExpect(status().isUnprocessableEntity());
        mvc.perform(multipart("/api/admin/pos/import/preview").file(new MockMultipartFile("file", "fake.xlsx", "application/octet-stream", "not really excel".getBytes())).header("Authorization", token))
                .andExpect(status().isOk());   // answered with an INVALID preview, not a server error

        JsonNode p = upload("calls.xlsx", xlsx(CALLS, rows(new Object[]{1, 1, "2026-01-01 10:00:00", "630-555-0000", "X", 1, null, null, null, ""})));
        mvc.perform(delete("/api/admin/pos/import/" + p.get("jobId").asText()).header("Authorization", token)).andExpect(status().isOk());
        mvc.perform(post("/api/admin/pos/import/" + p.get("jobId").asText() + "/confirm").header("Authorization", token)).andExpect(status().isUnprocessableEntity());
        assertThat(count("pos_call_log")).isZero();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM pos_import_job WHERE file_data IS NOT NULL", Long.class)).isZero();   // the file is not kept
    }
}
