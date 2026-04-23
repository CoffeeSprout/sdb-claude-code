package com.coffeesprout.slimschakelen.prices;

import com.coffeesprout.slimschakelen.energyzero.EnergyZeroClient;
import com.coffeesprout.slimschakelen.energyzero.EnergyZeroPrice;
import com.coffeesprout.slimschakelen.energyzero.EnergyZeroResponse;
import com.coffeesprout.slimschakelen.prices.exceptions.EnergyZeroUnavailableException;
import com.coffeesprout.slimschakelen.prices.exceptions.NoPriceDataException;
import com.fasterxml.jackson.databind.ObjectMapper;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.ws.rs.ProcessingException;
import jakarta.ws.rs.WebApplicationException;

import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.eclipse.microprofile.rest.client.inject.RestClient;

import java.io.IOException;
import java.io.InputStream;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

@ApplicationScoped
public class PriceFetchService {

    static final ZoneId AMSTERDAM = ZoneId.of("Europe/Amsterdam");

    /** EnergyZero wants dates like "2026-04-20T22:00:00.000Z". */
    private static final DateTimeFormatter ENERGYZERO_INSTANT =
        DateTimeFormatter.ofPattern("uuuu-MM-dd'T'HH:mm:ss.SSS'Z'").withZone(ZoneId.of("UTC"));

    @Inject @RestClient EnergyZeroClient client;
    @Inject SlotNormalizer normalizer;
    @Inject ObjectMapper objectMapper;

    @ConfigProperty(name = "slim-schakelen.demo-mode")
    Optional<String> demoMode;

    public NormalizedSlots fetch(Instant from, Instant till, UsageType usageType) {
        EnergyZeroResponse upstream = demoMode.filter("offline"::equalsIgnoreCase).isPresent()
            ? loadFallback(from, till, usageType)
            : callUpstream(from, till, usageType);

        if (upstream.prices() == null || upstream.prices().isEmpty()) {
            throw new NoPriceDataException(from, till);
        }

        return normalizer.normalize(upstream.prices(), from, till, usageType, AMSTERDAM);
    }

    private EnergyZeroResponse callUpstream(Instant from, Instant till, UsageType usageType) {
        try {
            return client.getPrices(
                ENERGYZERO_INSTANT.format(from),
                ENERGYZERO_INSTANT.format(till),
                4,                         // hourly; see research R-01
                usageType.upstreamCode(),
                true);                     // BTW-inclusive; see research R-07
        } catch (ProcessingException | WebApplicationException e) {
            throw new EnergyZeroUnavailableException(
                "EnergyZero upstream did not respond in time", e);
        }
    }

    private EnergyZeroResponse loadFallback(Instant from, Instant till, UsageType usageType) {
        List<EnergyZeroPrice> merged = new ArrayList<>();
        for (LocalDate date : datesInRange(from, till)) {
            EnergyZeroResponse r = loadFallbackForDate(date, usageType);
            if (r != null && r.prices() != null) {
                merged.addAll(r.prices());
            }
        }
        return new EnergyZeroResponse(merged, 4, from, till, null);
    }

    /**
     * Enumerate Amsterdam-local calendar dates covered by [from, till). An exact
     * midnight at till means the last day is exclusive.
     */
    private List<LocalDate> datesInRange(Instant from, Instant till) {
        LocalDate first = from.atZone(AMSTERDAM).toLocalDate();
        var tillLocal = till.atZone(AMSTERDAM);
        LocalDate last = tillLocal.toLocalDate();
        if (tillLocal.toLocalTime().equals(LocalTime.MIDNIGHT)) {
            last = last.minusDays(1);
        }
        List<LocalDate> dates = new ArrayList<>();
        for (LocalDate d = first; !d.isAfter(last); d = d.plusDays(1)) {
            dates.add(d);
        }
        return dates;
    }

    private EnergyZeroResponse loadFallbackForDate(LocalDate date, UsageType usageType) {
        // Prefer the usage-type-suffixed file. Fall back to the non-suffixed file
        // only for electricity, since that was the legacy convention — never
        // silently serve electricity prices for a gas request.
        String suffixed = "fallback/energyzero-" + date + "-"
            + usageType.name().toLowerCase(Locale.ROOT) + ".json";
        EnergyZeroResponse r = tryReadFallback(suffixed);
        if (r != null) return r;

        if (usageType == UsageType.ELECTRICITY) {
            return tryReadFallback("fallback/energyzero-" + date + ".json");
        }
        return null;
    }

    private EnergyZeroResponse tryReadFallback(String path) {
        try (InputStream in = Thread.currentThread().getContextClassLoader()
                                    .getResourceAsStream(path)) {
            if (in == null) return null;
            return objectMapper.readValue(in, EnergyZeroResponse.class);
        } catch (IOException e) {
            throw new EnergyZeroUnavailableException(
                "Failed to read offline fallback file: " + path, e);
        }
    }
}
