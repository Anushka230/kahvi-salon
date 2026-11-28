package com.kahvi.salon.service;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * Pure, side-effect-free slot arithmetic (no database, no clock), so it can be unit-tested exhaustively.
 * Works in LOCAL wall-clock minutes for the salon's day and converts to instants with the salon zone,
 * so daylight-saving changes are handled by java.time.
 */
public final class SlotCalculator {
    private SlotCalculator() { }

    public record TimeRange(LocalTime start, LocalTime end) { }
    public record Busy(Instant start, Instant blockedUntil) { }

    public record Params(LocalDate date, ZoneId zone, LocalTime windowStart, LocalTime windowEnd,
                         List<TimeRange> breaks, List<Busy> busy,
                         int durationMinutes, int bufferMinutes, int intervalMinutes, Instant earliestStart) { }

    /** @return start instants (ascending) at which a service of the given duration can begin. */
    public static List<Instant> compute(Params p) {
        List<Instant> out = new ArrayList<>();
        if (p.windowStart() == null || p.windowEnd() == null || !p.windowStart().isBefore(p.windowEnd())) return out;
        int winStart = p.windowStart().toSecondOfDay() / 60;
        int winEnd = p.windowEnd().toSecondOfDay() / 60;
        int step = Math.max(1, p.intervalMinutes());

        for (int m = winStart; m + p.durationMinutes() <= winEnd; m += step) {
            int end = m + p.durationMinutes();
            if (overlapsBreak(p.breaks(), m, end)) continue;

            ZonedDateTime zdt = ZonedDateTime.of(p.date(), LocalTime.ofSecondOfDay(m * 60L), p.zone());
            Instant start = zdt.toInstant();
            if (!out.isEmpty() && !start.isAfter(out.get(out.size() - 1))) continue;   // DST gap/overlap: keep strictly ascending, no duplicates
            if (p.earliestStart() != null && start.isBefore(p.earliestStart())) continue;

            Instant finish = start.plusSeconds(p.durationMinutes() * 60L);
            Instant blocked = finish.plusSeconds(p.bufferMinutes() * 60L);
            if (overlapsBusy(p.busy(), start, blocked)) continue;
            out.add(start);
        }
        return out;
    }

    private static boolean overlapsBreak(List<TimeRange> breaks, int startMin, int endMin) {
        for (TimeRange b : breaks) {
            int bs = b.start().toSecondOfDay() / 60;
            int be = b.end().toSecondOfDay() / 60;
            if (startMin < be && endMin > bs) return true;
        }
        return false;
    }

    private static boolean overlapsBusy(List<Busy> busy, Instant start, Instant blockedUntil) {
        for (Busy b : busy) {
            if (start.isBefore(b.blockedUntil()) && blockedUntil.isAfter(b.start())) return true;
        }
        return false;
    }
}
