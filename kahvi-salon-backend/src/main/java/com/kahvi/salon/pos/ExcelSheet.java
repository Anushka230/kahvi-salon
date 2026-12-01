package com.kahvi.salon.pos;

import com.github.pjfanning.xlsx.StreamingReader;
import com.kahvi.salon.exception.BusinessRuleException;
import org.apache.poi.hssf.usermodel.HSSFWorkbook;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DateUtil;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * Reads the first sheet of an .xlsx (streamed, so a 77,000-row export never sits in memory as a workbook) or an .xls file.
 * Every cell is handed over as trimmed text; dates and times keep an ISO form ("2026-12-10", "11:30:00", "2026-09-26T16:52:24.210")
 * so the importer does not depend on how a particular Excel file was formatted.
 */
public final class ExcelSheet {
    public static final int MAX_ROWS = 250_000;
    public static final int MAX_COLUMNS = 60;

    /** One data row: its 1-based Excel row number and its cells in header order. */
    public record Row(int number, String[] cells) {
        public String get(int i) { return i >= 0 && i < cells.length ? cells[i] : null; }
    }

    private ExcelSheet() { }

    public static boolean isXlsx(byte[] b) { return b.length > 4 && b[0] == 'P' && b[1] == 'K' && b[2] == 3 && b[3] == 4; }
    public static boolean isXls(byte[] b) { return b.length > 8 && (b[0] & 0xFF) == 0xD0 && (b[1] & 0xFF) == 0xCF && (b[2] & 0xFF) == 0x11 && (b[3] & 0xFF) == 0xE0; }

    /**
     * Reads the header row, passes it to {@code start} (which returns the consumer for the data rows, or throws to reject the file),
     * then hands every following non-empty row to that consumer.
     */
    public static void read(byte[] data, Function<List<String>, Consumer<Row>> start) {
        try {
            if (isXlsx(data)) { readXlsx(data, start); return; }
            if (isXls(data)) { readXls(data, start); return; }
        } catch (BusinessRuleException e) {
            throw e;
        } catch (Exception e) {
            throw new BusinessRuleException("This file could not be read as an Excel workbook. Is it damaged or password-protected?");
        }
        throw new BusinessRuleException("Only Excel files (.xlsx or .xls) can be imported.");
    }

    private static void readXlsx(byte[] data, Function<List<String>, Consumer<Row>> sink) throws IOException {
        try (Workbook wb = StreamingReader.builder().rowCacheSize(200).bufferSize(16384).open(new ByteArrayInputStream(data))) {
            walk(wb.getSheetAt(0), sink);
        }
    }

    private static void readXls(byte[] data, Function<List<String>, Consumer<Row>> sink) throws IOException {
        try (Workbook wb = new HSSFWorkbook(new ByteArrayInputStream(data))) {
            walk(wb.getSheetAt(0), sink);
        }
    }

    private static void walk(Sheet sheet, Function<List<String>, Consumer<Row>> start) {
        List<String> header = null;
        Consumer<Row> sink = null;
        int count = 0;
        for (org.apache.poi.ss.usermodel.Row row : sheet) {
            if (header == null) {
                header = new ArrayList<>();
                int n = Math.min(row.getLastCellNum(), MAX_COLUMNS);
                for (int c = 0; c < n; c++) {
                    String h = text(row.getCell(c));
                    header.add(h == null ? "" : h);
                }
                sink = start.apply(header);
                continue;
            }
            if (++count > MAX_ROWS) throw new BusinessRuleException("This file has more than " + MAX_ROWS + " rows, which is more than one import accepts.");
            String[] cells = new String[header.size()];
            boolean any = false;
            for (int c = 0; c < cells.length; c++) {
                cells[c] = text(row.getCell(c));
                any |= cells[c] != null;
            }
            if (any) sink.accept(new Row(row.getRowNum() + 1, cells));
        }
        if (header == null) throw new BusinessRuleException("The first sheet of this file is empty.");
    }

    /** One cell as text; null for blank cells. */
    static String text(Cell cell) {
        if (cell == null) return null;
        CellType type = cell.getCellType() == CellType.FORMULA ? cell.getCachedFormulaResultType() : cell.getCellType();
        switch (type) {
            case STRING: {
                String s = cell.getStringCellValue();
                return s == null || s.trim().isEmpty() ? null : s.trim();
            }
            case NUMERIC: {
                if (DateUtil.isCellDateFormatted(cell)) {
                    LocalDateTime d = cell.getLocalDateTimeCellValue();
                    if (d == null) return null;
                    if (d.toLocalDate().getYear() < 1901) return d.toLocalTime().toString();              // a time-only cell
                    if (d.toLocalTime().equals(LocalTime.MIDNIGHT)) return d.toLocalDate().toString();    // a date-only cell
                    return d.toString();
                }
                return new BigDecimal(Double.toString(cell.getNumericCellValue())).stripTrailingZeros().toPlainString();
            }
            case BOOLEAN: return cell.getBooleanCellValue() ? "1" : "0";
            default: return null;
        }
    }

    /** Date part of an ISO date or timestamp text; null when it is not one. */
    public static LocalDate parseDate(String s) {
        LocalDateTime t = parseDateTime(s);
        return t == null ? null : t.toLocalDate();
    }

    public static LocalDateTime parseDateTime(String s) {
        if (s == null) return null;
        try {
            String v = s.trim().replace(' ', 'T');
            if (v.length() == 10) v += "T00:00:00";
            LocalDateTime t = LocalDateTime.parse(v);
            return t.getYear() < 1901 ? null : t;
        } catch (RuntimeException e) {
            return null;
        }
    }

    public static LocalTime parseTime(String s) {
        if (s == null) return null;
        try {
            String v = s.trim();
            if (v.contains("T")) return LocalDateTime.parse(v).toLocalTime();
            if (v.length() >= 8) v = v.substring(0, 8);
            return LocalTime.parse(v.length() == 5 ? v + ":00" : v);
        } catch (RuntimeException e) {
            return null;
        }
    }
}
