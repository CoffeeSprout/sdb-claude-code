package com.coffeesprout.slimschakelen.prices;

import com.coffeesprout.slimschakelen.energyzero.EnergyZeroPrice;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SlotNormalizerTest {

    private static final ZoneId AMS = ZoneId.of("Europe/Amsterdam");

    private final SlotNormalizer normalizer = new SlotNormalizer();

    // ---------- helpers ----------

    /** Build 24 hourly entries covering a CEST calendar day (summer). */
    private static List<EnergyZeroPrice> summerDayHourlyEntries(int countFromZero) {
        // 2026-04-21 in CEST = [2026-04-20T22:00Z, 2026-04-21T22:00Z)
        List<EnergyZeroPrice> list = new ArrayList<>();
        Instant start = Instant.parse("2026-04-20T22:00:00Z");
        for (int i = 0; i < countFromZero; i++) {
            list.add(new EnergyZeroPrice(start.plusSeconds(3600L * i),
                                         new BigDecimal("0.13")));
        }
        return list;
    }

    private static Instant summerDayFromInstant()  { return Instant.parse("2026-04-20T22:00:00Z"); }
    private static Instant summerDayTillInstant()  { return Instant.parse("2026-04-21T22:00:00Z"); }

    /** Produce `count` hourly entries starting at `startInclusive`. */
    private static List<EnergyZeroPrice> hourlyEntries(Instant startInclusive, int count) {
        List<EnergyZeroPrice> out = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            out.add(new EnergyZeroPrice(startInclusive.plusSeconds(3600L * i),
                                        new BigDecimal("0.13")));
        }
        return out;
    }

    // ---------- tests ----------

    @Test
    void hourly24SlotsOnSummerDateProduceCESTElectricitySlots() {
        List<EnergyZeroPrice> upstream = summerDayHourlyEntries(24);

        NormalizedSlots out = normalizer.normalize(
            upstream, summerDayFromInstant(), summerDayTillInstant(),
            UsageType.ELECTRICITY, AMS);

        assertEquals(24, out.slots().size(), "expected 24 slots for a normal CEST day");
        assertInstanceOf(ElectricitySlot.class, out.slots().getFirst());
        // Summer → +02:00 offset
        assertEquals(ZoneOffset.ofHours(2), out.slots().getFirst().start().getOffset(),
                     "slot start should carry the CEST offset (+02:00)");
        // Contiguous: end(i) == start(i+1)
        for (int i = 0; i < out.slots().size() - 1; i++) {
            assertEquals(out.slots().get(i).end(), out.slots().get(i + 1).start(),
                         "slot " + i + " must be contiguous with slot " + (i + 1));
        }
        assertFalse(out.partial(), "fully populated day should not be partial");
    }

    @Test
    void inclusiveTillBoundaryIsDropped() {
        // 25 entries = 24 hours of a day + the boundary reading at tillInstant
        List<EnergyZeroPrice> upstream = summerDayHourlyEntries(25);

        NormalizedSlots out = normalizer.normalize(
            upstream, summerDayFromInstant(), summerDayTillInstant(),
            UsageType.ELECTRICITY, AMS);

        assertEquals(24, out.slots().size(),
                     "the reading at tillInstant (inclusive boundary) must be dropped");
    }

    @Test
    void duplicatesDeduplicated() {
        List<EnergyZeroPrice> upstream = new ArrayList<>(summerDayHourlyEntries(24));
        upstream.add(new EnergyZeroPrice(Instant.parse("2026-04-21T03:00:00Z"),
                                         new BigDecimal("0.99")));  // dup of slot index 5

        NormalizedSlots out = normalizer.normalize(
            upstream, summerDayFromInstant(), summerDayTillInstant(),
            UsageType.ELECTRICITY, AMS);

        assertEquals(24, out.slots().size(),
                     "duplicate readingDate entries must be deduplicated");
    }

    @Test
    void gasEmitsGasSlotsWithPricePerM3() {
        List<EnergyZeroPrice> upstream = summerDayHourlyEntries(24);

        NormalizedSlots out = normalizer.normalize(
            upstream, summerDayFromInstant(), summerDayTillInstant(),
            UsageType.GAS, AMS);

        assertEquals(24, out.slots().size());
        assertInstanceOf(GasSlot.class, out.slots().getFirst());
        GasSlot first = (GasSlot) out.slots().getFirst();
        assertEquals(new BigDecimal("0.13"), first.pricePerM3(),
                     "gas slot price field is pricePerM3");
    }

    @Test
    void partialWhenFewerSlotsThanExpected() {
        // 20 of 24 hours present on a normal day
        List<EnergyZeroPrice> upstream = summerDayHourlyEntries(20);

        NormalizedSlots out = normalizer.normalize(
            upstream, summerDayFromInstant(), summerDayTillInstant(),
            UsageType.ELECTRICITY, AMS);

        assertEquals(20, out.slots().size());
        assertTrue(out.partial(), "partial must be true when 20 of 24 expected slots present");
    }

    @Test
    void notPartialWhenAllSlotsPresent() {
        NormalizedSlots out = normalizer.normalize(
            summerDayHourlyEntries(24), summerDayFromInstant(), summerDayTillInstant(),
            UsageType.ELECTRICITY, AMS);

        assertFalse(out.partial(), "24 of 24 slots should not be partial");
    }

    @Test
    void dstSpringForwardDayIsNotPartial() {
        // 2026-03-29 in Europe/Amsterdam: 23-hour day (CET→CEST)
        // Local day spans 2026-03-28T23:00Z to 2026-03-29T22:00Z
        Instant from = LocalDate.of(2026, 3, 29).atStartOfDay(AMS).toInstant();
        Instant till = LocalDate.of(2026, 3, 30).atStartOfDay(AMS).toInstant();
        assertEquals(23, java.time.Duration.between(from, till).toHours(),
                     "sanity: spring-forward day must be 23 hours in Europe/Amsterdam");

        NormalizedSlots out = normalizer.normalize(
            hourlyEntries(from, 23), from, till, UsageType.ELECTRICITY, AMS);

        assertEquals(23, out.slots().size());
        assertFalse(out.partial(), "a complete 23-hour spring-forward day is not partial");
    }

    @Test
    void dstFallBackDayIsNotPartial() {
        // 2026-10-25 in Europe/Amsterdam: 25-hour day (CEST→CET)
        Instant from = LocalDate.of(2026, 10, 25).atStartOfDay(AMS).toInstant();
        Instant till = LocalDate.of(2026, 10, 26).atStartOfDay(AMS).toInstant();
        assertEquals(25, java.time.Duration.between(from, till).toHours(),
                     "sanity: fall-back day must be 25 hours in Europe/Amsterdam");

        NormalizedSlots out = normalizer.normalize(
            hourlyEntries(from, 25), from, till, UsageType.ELECTRICITY, AMS);

        assertEquals(25, out.slots().size());
        assertFalse(out.partial(), "a complete 25-hour fall-back day is not partial");
    }

    @Test
    void outOfOrderEntriesAreSortedAscending() {
        List<EnergyZeroPrice> upstream = new ArrayList<>(summerDayHourlyEntries(24));
        Collections.reverse(upstream);

        NormalizedSlots out = normalizer.normalize(
            upstream, summerDayFromInstant(), summerDayTillInstant(),
            UsageType.ELECTRICITY, AMS);

        for (int i = 0; i < out.slots().size() - 1; i++) {
            var a = out.slots().get(i).start();
            var b = out.slots().get(i + 1).start();
            if (!a.isBefore(b)) {
                throw new AssertionError("slots not ascending at index " + i + ": " + a + " !< " + b);
            }
        }
    }
}
