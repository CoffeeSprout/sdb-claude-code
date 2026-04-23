package com.coffeesprout.slimschakelen.prices;

import com.coffeesprout.slimschakelen.energyzero.EnergyZeroPrice;

import jakarta.enterprise.context.ApplicationScoped;

import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

@ApplicationScoped
public class SlotNormalizer {

    public NormalizedSlots normalize(List<EnergyZeroPrice> upstream,
                                     Instant fromInstant,
                                     Instant tillInstant,
                                     UsageType usageType,
                                     ZoneId zone) {
        List<EnergyZeroPrice> cleaned = dedupeSortTrim(upstream, tillInstant);
        Duration slotDuration = inferSlotDuration(cleaned);
        List<PriceSlot> slots = toSlots(cleaned, slotDuration, usageType, zone);
        boolean partial = slots.size() < expectedSlots(fromInstant, tillInstant, slotDuration);
        return new NormalizedSlots(slots, partial, slotDuration);
    }

    private long expectedSlots(Instant fromInstant, Instant tillInstant, Duration slotDuration) {
        long dayMinutes = Duration.between(fromInstant, tillInstant).toMinutes();
        long slotMinutes = Math.max(1L, slotDuration.toMinutes());
        return dayMinutes / slotMinutes;
    }

    private List<EnergyZeroPrice> dedupeSortTrim(List<EnergyZeroPrice> upstream,
                                                 Instant tillInstant) {
        Set<Instant> seen = new HashSet<>();
        List<EnergyZeroPrice> kept = new ArrayList<>(upstream.size());
        for (EnergyZeroPrice p : upstream) {
            if (p.readingDate().isBefore(tillInstant) && seen.add(p.readingDate())) {
                kept.add(p);
            }
        }
        kept.sort(Comparator.comparing(EnergyZeroPrice::readingDate));
        return kept;
    }

    private Duration inferSlotDuration(List<EnergyZeroPrice> cleaned) {
        if (cleaned.size() < 2) {
            return Duration.ofHours(1);
        }
        return Duration.between(cleaned.get(0).readingDate(), cleaned.get(1).readingDate());
    }

    private List<PriceSlot> toSlots(List<EnergyZeroPrice> cleaned,
                                    Duration slotDuration,
                                    UsageType usageType,
                                    ZoneId zone) {
        List<PriceSlot> slots = new ArrayList<>(cleaned.size());
        for (EnergyZeroPrice p : cleaned) {
            OffsetDateTime start = p.readingDate().atZone(zone).toOffsetDateTime();
            OffsetDateTime end   = start.plus(slotDuration);
            slots.add(buildSlot(usageType, start, end, p));
        }
        return slots;
    }

    private PriceSlot buildSlot(UsageType usageType,
                                OffsetDateTime start,
                                OffsetDateTime end,
                                EnergyZeroPrice p) {
        return switch (usageType) {
            case ELECTRICITY -> new ElectricitySlot(start, end, p.price());
            case GAS         -> new GasSlot(start, end, p.price());
        };
    }
}
