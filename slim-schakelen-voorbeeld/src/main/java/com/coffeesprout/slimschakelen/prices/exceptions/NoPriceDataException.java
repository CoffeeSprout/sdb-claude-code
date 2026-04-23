package com.coffeesprout.slimschakelen.prices.exceptions;

import java.time.Instant;

public class NoPriceDataException extends RuntimeException {

    private final Instant from;
    private final Instant till;

    public NoPriceDataException(Instant from, Instant till) {
        super("No price data available for range [" + from + ", " + till + ")");
        this.from = from;
        this.till = till;
    }

    public Instant from() {
        return from;
    }

    public Instant till() {
        return till;
    }
}
