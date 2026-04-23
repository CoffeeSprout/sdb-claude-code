package com.coffeesprout.slimschakelen.optimalwindow;

import com.coffeesprout.slimschakelen.optimalwindow.exceptions.DeadlineBeyondHorizonException;
import com.coffeesprout.slimschakelen.prices.NormalizedSlots;
import com.coffeesprout.slimschakelen.prices.PriceFetchService;
import com.coffeesprout.slimschakelen.prices.PriceSlot;
import com.coffeesprout.slimschakelen.prices.UsageType;
import com.coffeesprout.slimschakelen.prices.exceptions.InvalidRequestException;
import com.coffeesprout.slimschakelen.prices.exceptions.NoPriceDataException;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import java.util.List;

@ApplicationScoped
public class OptimalWindowService {

    @Inject PriceFetchService priceFetchService;
    @Inject OptimalWindowFinder finder;
    @Inject Clock clock;

    public OptimalWindowResponse find(String durationHoursRaw,
                                      String deadlineRaw,
                                      String usageTypeRaw) {
        double durationHours = parseDurationHours(durationHoursRaw);
        OffsetDateTime deadline = parseDeadline(deadlineRaw);
        UsageType usageType = UsageType.fromParam(usageTypeRaw);
        OffsetDateTime now = OffsetDateTime.now(clock);

        if (!deadline.isAfter(now)) {
            throw new InvalidRequestException(
                "invalid_deadline", "deadline must be in the future");
        }

        NormalizedSlots ns;
        try {
            ns = priceFetchService.fetch(now.toInstant(), deadline.toInstant(), usageType);
        } catch (NoPriceDataException e) {
            // No data at all for [now, deadline): knownUntil is effectively "now"
            throw new DeadlineBeyondHorizonException(now);
        }

        List<PriceSlot> slots = ns.slots();
        OffsetDateTime knownUntil = slots.get(slots.size() - 1).end();
        if (deadline.isAfter(knownUntil)) {
            throw new DeadlineBeyondHorizonException(knownUntil);
        }

        return finder.find(slots, ns.slotDuration(), now, deadline, durationHours);
    }

    private double parseDurationHours(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new InvalidRequestException(
                "missing_parameter", "Required query parameter 'durationHours' is missing");
        }
        double value;
        try {
            value = Double.parseDouble(raw);
        } catch (NumberFormatException e) {
            throw new InvalidRequestException(
                "invalid_duration", "durationHours must be a positive number");
        }
        if (!Double.isFinite(value) || value <= 0.0) {
            throw new InvalidRequestException(
                "invalid_duration", "durationHours must be a positive number");
        }
        return value;
    }

    private OffsetDateTime parseDeadline(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new InvalidRequestException(
                "missing_parameter", "Required query parameter 'deadline' is missing");
        }
        try {
            return OffsetDateTime.parse(raw);
        } catch (DateTimeParseException e) {
            throw new InvalidRequestException(
                "invalid_deadline", "deadline must be an ISO 8601 timestamp with offset");
        }
    }
}
