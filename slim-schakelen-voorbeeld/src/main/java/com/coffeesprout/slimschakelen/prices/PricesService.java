package com.coffeesprout.slimschakelen.prices;

import com.coffeesprout.slimschakelen.prices.exceptions.HorizonExceededException;
import com.coffeesprout.slimschakelen.prices.exceptions.InvalidRequestException;
import com.coffeesprout.slimschakelen.prices.exceptions.NoPriceDataException;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;

@ApplicationScoped
public class PricesService {

    private static final ZoneId AMSTERDAM = ZoneId.of("Europe/Amsterdam");

    /** Strict YYYY-MM-DD parser — rejects e.g. "2026-4-21" or "22-04-2026". */
    private static final DateTimeFormatter STRICT_ISO_DATE =
        DateTimeFormatter.ofPattern("uuuu-MM-dd").withResolverStyle(ResolverStyle.STRICT);

    @Inject PriceFetchService priceFetchService;

    public PricesResponse getPrices(String dateParam, String usageTypeParam) {
        LocalDate date = parseDate(dateParam);
        UsageType usageType = UsageType.fromParam(usageTypeParam);

        Instant fromInstant = date.atStartOfDay(AMSTERDAM).toInstant();
        Instant tillInstant = date.plusDays(1).atStartOfDay(AMSTERDAM).toInstant();

        NormalizedSlots result;
        try {
            result = priceFetchService.fetch(fromInstant, tillInstant, usageType);
        } catch (NoPriceDataException e) {
            throw new HorizonExceededException(date);
        }

        return new PricesResponse(result.slots(), result.partial());
    }

    private LocalDate parseDate(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new InvalidRequestException(
                "missing_parameter", "Required query parameter 'date' is missing");
        }
        try {
            return LocalDate.parse(raw, STRICT_ISO_DATE);
        } catch (DateTimeParseException e) {
            throw new InvalidRequestException(
                "invalid_date", "date must be in YYYY-MM-DD format");
        }
    }
}
