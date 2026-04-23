package com.coffeesprout.slimschakelen.optimalwindow;

import com.coffeesprout.slimschakelen.optimalwindow.exceptions.DurationExceedsWindowException;
import com.coffeesprout.slimschakelen.prices.ElectricitySlot;
import com.coffeesprout.slimschakelen.prices.GasSlot;
import com.coffeesprout.slimschakelen.prices.PriceSlot;

import jakarta.enterprise.context.ApplicationScoped;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@ApplicationScoped
public class OptimalWindowFinder {

    private static final int AVERAGE_SCALE = 6;
    private static final int SAVINGS_SCALE = 4;
    /** ≥ 75 % of a window's slots must be known prices. */
    private static final int MIN_PRESENT_PERCENT = 75;

    public OptimalWindowResponse find(List<PriceSlot> slots,
                                      Duration slotDuration,
                                      OffsetDateTime now,
                                      OffsetDateTime deadline,
                                      double durationHours) {
        OffsetDateTime searchStart = firstSlotStartAtOrAfter(slots, now);
        int slotsNeeded = computeSlotsNeeded(durationHours, slotDuration);

        List<ExpectedSlot> grid = buildExpectedGrid(slots, searchStart, deadline, slotDuration);
        if (grid.size() < slotsNeeded) {
            throw new DurationExceedsWindowException(
                "Requested duration (" + slotsNeeded + " slots) exceeds the "
                + grid.size() + " available slot(s) before the deadline");
        }

        WindowCandidate best = null;
        WindowCandidate worst = null;
        for (int i = 0; i + slotsNeeded <= grid.size(); i++) {
            WindowCandidate cand = evaluateWindow(grid, i, slotsNeeded);
            if (cand == null) continue;
            if (best == null || cand.avg().compareTo(best.avg()) < 0) best = cand;
            if (worst == null || cand.avg().compareTo(worst.avg()) > 0) worst = cand;
        }

        if (best == null) {
            throw new DurationExceedsWindowException(
                "No window of " + slotsNeeded
                + " slots could be formed with at least 75% known prices");
        }

        return buildResponse(grid, best, worst, slotsNeeded);
    }

    private OffsetDateTime firstSlotStartAtOrAfter(List<PriceSlot> slots, OffsetDateTime now) {
        for (PriceSlot s : slots) {
            if (!s.start().isBefore(now)) return s.start();
        }
        throw new DurationExceedsWindowException(
            "No price slot at or after the current time is available");
    }

    private int computeSlotsNeeded(double durationHours, Duration slotDuration) {
        long slotMinutes = Math.max(1L, slotDuration.toMinutes());
        long needed = Math.round(durationHours * 60.0 / slotMinutes);
        needed = Math.max(1L, needed);
        // Clamp before the grid-size comparison picks it up as a regular
        // too-long-to-fit request — anything that doesn't fit in an int was
        // always going to throw below, this just keeps the cast safe.
        return (int) Math.min(needed, Integer.MAX_VALUE);
    }

    private List<ExpectedSlot> buildExpectedGrid(List<PriceSlot> slots,
                                                 OffsetDateTime searchStart,
                                                 OffsetDateTime deadline,
                                                 Duration slotDuration) {
        Map<OffsetDateTime, PriceSlot> byStart = new HashMap<>();
        for (PriceSlot s : slots) {
            byStart.put(s.start(), s);
        }
        List<ExpectedSlot> grid = new ArrayList<>();
        OffsetDateTime cursor = searchStart;
        while (!cursor.plus(slotDuration).isAfter(deadline)) {
            grid.add(new ExpectedSlot(cursor, cursor.plus(slotDuration), byStart.get(cursor)));
            cursor = cursor.plus(slotDuration);
        }
        return grid;
    }

    private WindowCandidate evaluateWindow(List<ExpectedSlot> grid, int start, int slotsNeeded) {
        BigDecimal sum = BigDecimal.ZERO;
        int present = 0;
        List<OptimalWindowSlot> presentSlots = new ArrayList<>(slotsNeeded);
        for (int j = start; j < start + slotsNeeded; j++) {
            ExpectedSlot e = grid.get(j);
            if (e.actual() == null) continue;
            BigDecimal price = priceOf(e.actual());
            sum = sum.add(price);
            present++;
            presentSlots.add(new OptimalWindowSlot(e.start(), e.end(), price));
        }
        if (present * 100 < slotsNeeded * MIN_PRESENT_PERCENT) return null;
        BigDecimal avg = sum.divide(BigDecimal.valueOf(present), AVERAGE_SCALE, RoundingMode.HALF_UP);
        return new WindowCandidate(start, avg, present, presentSlots);
    }

    private OptimalWindowResponse buildResponse(List<ExpectedSlot> grid,
                                                WindowCandidate best,
                                                WindowCandidate worst,
                                                int slotsNeeded) {
        OffsetDateTime startTime = grid.get(best.startIdx()).start();
        OffsetDateTime endTime = grid.get(best.startIdx() + slotsNeeded - 1).end();
        BigDecimal savings = computeSavings(best.avg(), worst.avg());
        boolean partial = best.present() < slotsNeeded;
        return new OptimalWindowResponse(
            startTime, endTime,
            best.avg(), worst.avg(), savings,
            best.presentSlots(), partial);
    }

    private BigDecimal computeSavings(BigDecimal best, BigDecimal worst) {
        if (worst.signum() <= 0) {
            return BigDecimal.ZERO.setScale(SAVINGS_SCALE, RoundingMode.HALF_UP);
        }
        return worst.subtract(best).divide(worst, SAVINGS_SCALE, RoundingMode.HALF_UP);
    }

    private static BigDecimal priceOf(PriceSlot s) {
        return switch (s) {
            case ElectricitySlot es -> es.pricePerKwh();
            case GasSlot gs -> gs.pricePerM3();
        };
    }

}
