package com.kahvi.salon.pos;

import java.util.List;

/** What the Excel import endpoints return. Nothing here carries a full phone number. */
public final class ImportDtos {
    private ImportDtos() { }

    public record Issue(String message, long count) { }

    /**
     * The preview of one uploaded file. {@code status}: READY (can be imported), ALREADY_IMPORTED (this exact file was imported before),
     * NOTHING_NEW (every record is already in the database) or INVALID (wrong columns / unreadable; see {@code message}).
     * Counts are Excel rows, except {@code records}/{@code newRecords}, which count appointments for the appointment export.
     */
    public record Preview(String jobId, String fileName, long sizeBytes, String source, String sourceLabel, String status, String message,
                          long rowsRead, long records, long newRecords, long rowsToImport, long duplicateRows, long failedRows,
                          String dateFrom, String dateTo, List<Issue> issues, List<String> sampleColumns, List<List<String>> sampleRows) { }

    public record Result(long batchId, String source, String fileName, long rowsRead, long rowsLoaded, long rowsDuplicate, long rowsFailed, String status) { }
}
