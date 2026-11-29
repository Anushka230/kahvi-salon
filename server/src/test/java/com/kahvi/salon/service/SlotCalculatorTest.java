package com.kahvi.salon.service;

import com.kahvi.salon.service.SlotCalculator.Busy;
import com.kahvi.salon.service.SlotCalculator.Params;
import com.kahvi.salon.service.SlotCalculator.TimeRange;
import org.junit.jupiter.api.Test;

import java.time.*;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class SlotCalculatorTest {

    private static final ZoneId CHI = ZoneId.of("America/Chicago");
    private static final LocalDate DAY = LocalDate.of(2027, 1, 12);   // a plain winter Tuesday (CST, UTC-6)

    private static Instant at(LocalDate d, int h, int m) { return ZonedDateTime.of(d, LocalTime.of(h, m), CHI).toInstant(); }

    private static Params params(int fromH, int toH, List<TimeRange> breaks, List<Busy> busy, int dur, int buffer, int interval, Instant earliest) {
        return new Params(DAY, CHI, LocalTime.of(fromH, 0), LocalTime.of(toH, 0), breaks, busy, dur, buffer, interval, earliest);
    }

    @Test
    void generatesSlotsUpToLastStartThatFinishesInsideTheWindow() {
        var slots = SlotCalculator.compute(params(10, 12, List.of(), List.of(), 60, 0, 30, null));
        assertThat(slots).containsExactly(at(DAY, 10, 0), at(DAY, 10, 30), at(DAY, 11, 0));
    }

    @Test
    void serviceLongerThanWindowYieldsNothing() {
        assertThat(SlotCalculator.compute(params(10, 11, List.of(), List.of(), 90, 0, 15, null))).isEmpty();
    }

    @Test
    void breaksRemoveOverlappingStarts() {
        var lunch = new TimeRange(LocalTime.of(13, 0), LocalTime.of(14, 0));
        var slots = SlotCalculator.compute(params(12, 15, List.of(lunch), List.of(), 60, 0, 30, null));
        // 12:00-13:00 fits before lunch; 12:30 would run into it; 14:00 and 14:00-15:00 fit after.
        assertThat(slots).containsExactly(at(DAY, 12, 0), at(DAY, 14, 0));
    }

    @Test
    void existingAppointmentAndItsBufferBlockOverlaps() {
        var busy = new Busy(at(DAY, 11, 0), at(DAY, 12, 10));   // 11:00-12:00 booked + 10 min buffer
        var slots = SlotCalculator.compute(params(10, 14, List.of(), List.of(busy), 60, 10, 30, null));
        // 10:00 would block until 11:10 (overlaps the 11:00 booking) -> excluded; 10:00 impossible, 12:30 first free.
        assertThat(slots).containsExactly(at(DAY, 12, 30), at(DAY, 13, 0));
    }

    @Test
    void bufferAfterNewSlotMustNotRunIntoNextBooking() {
        var busy = new Busy(at(DAY, 11, 0), at(DAY, 11, 40));   // 11:00-11:30 + 10 min buffer
        var slots = SlotCalculator.compute(params(10, 12, List.of(), List.of(busy), 30, 10, 15, null));
        // 10:15 + 30 min + 10 buffer = 10:55 ok; 10:30 would block until 11:10 -> overlap.
        assertThat(slots).contains(at(DAY, 10, 0), at(DAY, 10, 15)).doesNotContain(at(DAY, 10, 30), at(DAY, 10, 45));
    }

    @Test
    void earliestStartHidesPastAndShortNoticeSlots() {
        var slots = SlotCalculator.compute(params(10, 12, List.of(), List.of(), 30, 0, 30, at(DAY, 10, 45)));
        assertThat(slots).containsExactly(at(DAY, 11, 0), at(DAY, 11, 30));
    }

    @Test
    void localTimesMapToCorrectUtcOffsetsAcrossDaylightSavingChanges() {
        LocalDate summer = LocalDate.of(2027, 7, 13);   // CDT = UTC-5
        LocalDate winter = LocalDate.of(2027, 1, 12);   // CST = UTC-6
        var s = SlotCalculator.compute(new Params(summer, CHI, LocalTime.of(10, 0), LocalTime.of(11, 0), List.of(), List.of(), 60, 0, 60, null));
        var w = SlotCalculator.compute(new Params(winter, CHI, LocalTime.of(10, 0), LocalTime.of(11, 0), List.of(), List.of(), 60, 0, 60, null));
        assertThat(s).containsExactly(Instant.parse("2027-07-13T15:00:00Z"));
        assertThat(w).containsExactly(Instant.parse("2027-01-12T16:00:00Z"));
    }

    @Test
    void dstTransitionDaysStillProduceCorrectBusinessHourSlots() {
        LocalDate springForward = LocalDate.of(2027, 3, 14);   // clocks jump 2:00 -> 3:00
        LocalDate fallBack = LocalDate.of(2027, 11, 7);        // clocks repeat 1:00-2:00
        var spring = SlotCalculator.compute(new Params(springForward, CHI, LocalTime.of(9, 0), LocalTime.of(10, 0), List.of(), List.of(), 60, 0, 60, null));
        var fall = SlotCalculator.compute(new Params(fallBack, CHI, LocalTime.of(9, 0), LocalTime.of(10, 0), List.of(), List.of(), 60, 0, 60, null));
        assertThat(spring).containsExactly(Instant.parse("2027-03-14T14:00:00Z"));   // 9:00 CDT
        assertThat(fall).containsExactly(Instant.parse("2027-11-07T15:00:00Z"));     // 9:00 CST
    }

    @Test
    void nonexistentSpringForwardLocalTimesNeverProduceDuplicateOrUnorderedSlots() {
        LocalDate springForward = LocalDate.of(2027, 3, 14);
        var slots = SlotCalculator.compute(new Params(springForward, CHI, LocalTime.of(1, 0), LocalTime.of(5, 0), List.of(), List.of(), 30, 0, 30, null));
        assertThat(slots).doesNotHaveDuplicates().isSorted();
    }

    @Test
    void emptyOrInvertedWindowYieldsNothing() {
        assertThat(SlotCalculator.compute(params(12, 12, List.of(), List.of(), 30, 0, 15, null))).isEmpty();
    }
}
