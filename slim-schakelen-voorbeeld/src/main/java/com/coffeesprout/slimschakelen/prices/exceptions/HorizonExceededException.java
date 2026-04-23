package com.coffeesprout.slimschakelen.prices.exceptions;

import java.time.LocalDate;

public class HorizonExceededException extends RuntimeException {

    private final LocalDate requestedDate;

    public HorizonExceededException(LocalDate requestedDate) {
        super("No prices available for " + requestedDate);
        this.requestedDate = requestedDate;
    }

    public LocalDate requestedDate() {
        return requestedDate;
    }
}
