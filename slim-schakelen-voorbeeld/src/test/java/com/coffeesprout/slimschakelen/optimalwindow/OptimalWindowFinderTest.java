package com.coffeesprout.slimschakelen.optimalwindow;

import com.coffeesprout.slimschakelen.optimalwindow.exceptions.DurationExceedsWindowException;
import com.coffeesprout.slimschakelen.prices.ElectricitySlot;
import com.coffeesprout.slimschakelen.prices.GasSlot;
import com.coffeesprout.slimschakelen.prices.PriceSlot;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class OptimalWindowFinderTest {

    private static final ZoneOffset CEST = ZoneOffset.ofHours(2);
    private static final Duration QUARTER = Duration.ofMinutes(15);
    private static final Duration HOUR = Duration.ofHours(1);
    private static final OffsetDateTime DAY = OffsetDateTime.of(2026, 4, 23, 0, 0, 0, 0, CEST);

    private final OptimalWindowFinder finder = new OptimalWindowFinder();

    // ---------- helpers ----------

    private static List<PriceSlot> electricityQuarterSlots(OffsetDateTime start, String... prices) {
        List<PriceSlot> list = new ArrayList<>(prices.length);
        OffsetDateTime cursor = start;
        for (String p : prices) {
            list.add(new ElectricitySlot(cursor, cursor.plus(QUARTER), new BigDecimal(p)));
            cursor = cursor.plus(QUARTER);
        }
        return list;
    }

    private static List<PriceSlot> gasHourlySlots(OffsetDateTime start, String... prices) {
        List<PriceSlot> list = new ArrayList<>(prices.length);
        OffsetDateTime cursor = start;
        for (String p : prices) {
            list.add(new GasSlot(cursor, cursor.plus(HOUR), new BigDecimal(p)));
            cursor = cursor.plus(HOUR);
        }
        return list;
    }

    private static BigDecimal bd(String s) { return new BigDecimal(s); }

    // ---------- tests ----------

    @Test
    void happyPathElectricityPicksCheapestContiguousQuarterWindow() {
        // 8 quarter slots starting at 14:00+02:00; slotsNeeded=4 (1h)
        //   i: 0     1     2     3     4     5     6     7
        // val: .20   .10   .05   .03   .04   .08   .15   .20
        // windows of 4:
        //   [0..3] avg = (.20+.10+.05+.03)/4 = .0950
        //   [1..4] avg = (.10+.05+.03+.04)/4 = .0550
        //   [2..5] avg = (.05+.03+.04+.08)/4 = .0500  <- best
        //   [3..6] avg = (.03+.04+.08+.15)/4 = .0750
        //   [4..7] avg = (.04+.08+.15+.20)/4 = .1175  <- worst
        OffsetDateTime start = DAY.plusHours(14);
        List<PriceSlot> slots = electricityQuarterSlots(start,
            "0.20", "0.10", "0.05", "0.03", "0.04", "0.08", "0.15", "0.20");

        OffsetDateTime now = start;                // align exactly to first slot
        OffsetDateTime deadline = start.plusHours(2);  // after last slot

        OptimalWindowResponse out = finder.find(slots, QUARTER, now, deadline, 1.0);

        assertEquals(start.plusMinutes(30), out.startTime());
        assertEquals(start.plusMinutes(30 + 60), out.endTime());
        assertEquals(bd("0.050000"), out.averagePrice());
        // savings = (.1175 - .0500) / .1175 = 0.5744680851... → scale=4 HALF_UP = 0.5745
        assertEquals(bd("0.5745"), out.savingsVsWorst());
        assertFalse(out.partial());
        assertEquals(4, out.pricesPerSlot().size());
        assertEquals(bd("0.05"), out.pricesPerSlot().get(0).price());
        assertEquals(bd("0.03"), out.pricesPerSlot().get(1).price());
    }

    @Test
    void happyPathGasPicksCheapestHourlyWindow() {
        // 6 hourly slots starting at 10:00+02:00; slotsNeeded=2
        //   i:   0    1    2    3    4    5
        // val: .40  .35  .30  .45  .50  .55
        // windows of 2:
        //   [0..1] avg = .375
        //   [1..2] avg = .325  <- best
        //   [2..3] avg = .375
        //   [3..4] avg = .475
        //   [4..5] avg = .525  <- worst
        OffsetDateTime start = DAY.plusHours(10);
        List<PriceSlot> slots = gasHourlySlots(start,
            "0.40", "0.35", "0.30", "0.45", "0.50", "0.55");

        OptimalWindowResponse out = finder.find(slots, HOUR, start, start.plusHours(6), 2.0);

        assertEquals(start.plusHours(1), out.startTime());
        assertEquals(start.plusHours(3), out.endTime());
        assertEquals(bd("0.325000"), out.averagePrice());
        // savings = (.525 - .325) / .525 = 0.3810
        assertEquals(bd("0.3810"), out.savingsVsWorst());
        assertFalse(out.partial());
        assertEquals(2, out.pricesPerSlot().size());
    }

    @Test
    void floatDurationTwoPointFiveHoursProducesTenQuarterSlots() {
        // slotsNeeded = Math.round(2.5 * 60 / 15) = 10
        OffsetDateTime start = DAY.plusHours(14);
        List<PriceSlot> slots = electricityQuarterSlots(start,
            "0.10", "0.10", "0.10", "0.10", "0.10", "0.10", "0.10", "0.10",
            "0.10", "0.10", "0.10", "0.10");

        OptimalWindowResponse out = finder.find(slots, QUARTER, start, start.plusHours(3), 2.5);

        assertEquals(10, out.pricesPerSlot().size());
        assertEquals(Duration.ofMinutes(150),
            Duration.between(out.startTime(), out.endTime()));
    }

    @Test
    void floatDurationRoundsHalfUp() {
        // slotsNeeded = Math.round(2.3 * 60 / 15) = round(9.2) = 9
        OffsetDateTime start = DAY.plusHours(14);
        List<PriceSlot> slots = electricityQuarterSlots(start,
            "0.10", "0.10", "0.10", "0.10", "0.10", "0.10", "0.10", "0.10", "0.10", "0.10");

        OptimalWindowResponse out = finder.find(slots, QUARTER, start, start.plusHours(3), 2.3);

        assertEquals(9, out.pricesPerSlot().size());
        assertEquals(Duration.ofMinutes(9 * 15),
            Duration.between(out.startTime(), out.endTime()));
    }

    @Test
    void durationLessThanHourClampsToOneSlot() {
        // slotsNeeded = Math.max(1, Math.round(0.1 * 4)) = Math.max(1, 0) = 1
        OffsetDateTime start = DAY.plusHours(14);
        List<PriceSlot> slots = electricityQuarterSlots(start, "0.20", "0.05", "0.10");

        OptimalWindowResponse out = finder.find(slots, QUARTER, start, start.plusHours(1), 0.1);

        assertEquals(1, out.pricesPerSlot().size());
        assertEquals(bd("0.050000"), out.averagePrice());
    }

    @Test
    void windowWithGapIsEligibleAtSeventyFivePercent() {
        // 6 quarter slots starting at 14:00; drop slot index 2 (14:30 slot).
        // slotsNeeded = 4.
        // Grid will be: 14:00, 14:15, 14:30(missing), 14:45, 15:00, 15:15
        // windows:
        //   [0..3]: 3/4 present -> eligible, avg = (.10+.10+.10)/3 = .10
        //   [1..4]: 3/4 present -> eligible, avg = (.10+.10+.10)/3 = .10
        //   [2..5]: 3/4 present -> eligible, avg = (.10+.10+.10)/3 = .10
        // All tied; earliest wins; all slots same price → partial must be true.
        OffsetDateTime start = DAY.plusHours(14);
        List<PriceSlot> slots = new ArrayList<>(electricityQuarterSlots(start,
            "0.10", "0.10", "0.10", "0.10", "0.10", "0.10"));
        slots.remove(2);  // drop 14:30 slot

        OptimalWindowResponse out = finder.find(slots, QUARTER, start, start.plusHours(2), 1.0);

        assertTrue(out.partial(), "window spans a gap; partial must be true");
        assertEquals(3, out.pricesPerSlot().size(), "missing slot is omitted from pricesPerSlot");
        assertEquals(start, out.startTime(), "tie-break: earliest window wins");
        assertEquals(start.plus(QUARTER.multipliedBy(4)), out.endTime());
    }

    @Test
    void windowWithLessThanSeventyFivePercentKnownIsNotEligible() {
        // If the 75% threshold were not enforced, the two cheap slots at the
        // start would win via a 2-of-4 partial (avg ~0.01). With the threshold
        // enforced those windows are rejected; the algorithm must pick a
        // later eligible window (avg 0.10).
        OffsetDateTime start = DAY.plusHours(14);
        List<PriceSlot> full = electricityQuarterSlots(start,
            "0.01", "0.01", "0.50", "0.50", "0.10", "0.10", "0.10", "0.10");
        List<PriceSlot> slots = new ArrayList<>(full);
        slots.remove(3);  // drop 14:45
        slots.remove(2);  // drop 14:30

        OptimalWindowResponse out = finder.find(slots, QUARTER, start, start.plusHours(2), 1.0);

        // Eligible windows are [3..6] (avg 0.10 over 3 present slots) and
        // [4..7] (avg 0.10 over 4 present slots). Tie → earliest wins → [3..6].
        assertEquals(bd("0.100000"), out.averagePrice(),
            "the cheap-but-only-50%-known window [0..3] must be rejected");
        assertTrue(out.partial(), "chosen window [3..6] still contains the 14:45 gap");
        assertEquals(3, out.pricesPerSlot().size(),
            "missing slot is omitted from pricesPerSlot");
        assertEquals(start.plus(QUARTER.multipliedBy(3)), out.startTime(),
            "first eligible window begins at 14:45 (grid index 3)");
    }

    @Test
    void allWindowsBelowSeventyFivePercentThrows() {
        // 5 slots expected in grid, 3 of which are missing — no window of 4
        // can ever reach 75%.
        OffsetDateTime start = DAY.plusHours(14);
        // Only keep slot at 14:00 and 14:15, drop the rest (grid will be size 5)
        List<PriceSlot> slots = electricityQuarterSlots(start, "0.10", "0.10");

        assertThrows(DurationExceedsWindowException.class,
            () -> finder.find(slots, QUARTER, start, start.plus(QUARTER.multipliedBy(5)), 1.0));
    }

    @Test
    void tieBreakPicksEarliestWindow() {
        // 6 slots, pattern creates two equal minima.
        //   i: 0    1    2    3    4    5
        // val: .10  .05  .05  .05  .05  .10
        // slotsNeeded=3:
        //   [0..2] avg = .0667
        //   [1..3] avg = .0500  <- best
        //   [2..4] avg = .0500  <- tied
        //   [3..5] avg = .0667
        OffsetDateTime start = DAY.plusHours(14);
        List<PriceSlot> slots = electricityQuarterSlots(start,
            "0.10", "0.05", "0.05", "0.05", "0.05", "0.10");

        OptimalWindowResponse out = finder.find(slots, QUARTER, start, start.plusHours(2), 0.75);

        assertEquals(start.plus(QUARTER), out.startTime(),
            "on tied averages the earliest window wins");
        assertEquals(3, out.pricesPerSlot().size());
    }

    @Test
    void savingsVsWorstClampsToZeroWhenWorstIsNegative() {
        // All negative prices. worst avg is negative → formula undefined →
        // savings must be 0.0000 rather than a weird negative/large number.
        OffsetDateTime start = DAY.plusHours(14);
        List<PriceSlot> slots = electricityQuarterSlots(start,
            "-0.05", "-0.08", "-0.10", "-0.03");

        OptimalWindowResponse out = finder.find(slots, QUARTER, start, start.plusHours(1), 0.5);

        assertEquals(bd("0.0000"), out.savingsVsWorst());
    }

    @Test
    void slotsNeededLargerThanAvailableGridThrows() {
        OffsetDateTime start = DAY.plusHours(14);
        List<PriceSlot> slots = electricityQuarterSlots(start, "0.10", "0.10");

        // deadline permits only 2 slots but duration needs 4
        assertThrows(DurationExceedsWindowException.class,
            () -> finder.find(slots, QUARTER, start, start.plus(QUARTER.multipliedBy(2)), 1.0));
    }

    @Test
    void searchStartAlignsToFirstSlotAtOrAfterNow() {
        // The 14:00 slot has by far the lowest price; if it were wrongly
        // considered eligible (i.e. alignment to `now` were broken), the
        // algorithm would pick a window starting at 14:00. With correct
        // alignment the window must start at 14:15 instead.
        OffsetDateTime start = DAY.plusHours(14);
        List<PriceSlot> slots = electricityQuarterSlots(start,
            "0.01", "0.50", "0.50", "0.50", "0.50");

        OffsetDateTime now = start.plusMinutes(7);   // inside the 14:00 slot
        OptimalWindowResponse out = finder.find(slots, QUARTER, now, start.plusHours(2), 0.5);

        assertEquals(start.plus(QUARTER), out.startTime(),
            "window must start at the first slot boundary at or after `now`");
        assertEquals(bd("0.500000"), out.averagePrice(),
            "cheap 14:00 slot is excluded because it's in the past");
    }

    @Test
    void noSlotsAtOrAfterNowThrows() {
        // All data is in the past relative to `now`.
        OffsetDateTime start = DAY.plusHours(14);
        List<PriceSlot> slots = electricityQuarterSlots(start, "0.10", "0.10", "0.10", "0.10");

        OffsetDateTime now = start.plusHours(3);

        assertThrows(DurationExceedsWindowException.class,
            () -> finder.find(slots, QUARTER, now, now.plusHours(2), 1.0));
    }

    @Test
    void pricesPerSlotStartsEqualWindowStartAndEndsAlignContiguously() {
        OffsetDateTime start = DAY.plusHours(14);
        List<PriceSlot> slots = electricityQuarterSlots(start,
            "0.10", "0.05", "0.05", "0.05", "0.20");

        OptimalWindowResponse out = finder.find(slots, QUARTER, start, start.plusHours(2), 0.75);

        assertEquals(out.startTime(), out.pricesPerSlot().get(0).start());
        for (int i = 0; i < out.pricesPerSlot().size() - 1; i++) {
            assertEquals(out.pricesPerSlot().get(i).end(),
                         out.pricesPerSlot().get(i + 1).start(),
                         "pricesPerSlot must be contiguous");
        }
        assertEquals(out.endTime(),
            out.pricesPerSlot().get(out.pricesPerSlot().size() - 1).end());
    }
}
