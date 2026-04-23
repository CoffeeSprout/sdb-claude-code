package com.coffeesprout.slimschakelen.prices.exceptions;

public class EnergyZeroUnavailableException extends RuntimeException {

    public EnergyZeroUnavailableException(String message, Throwable cause) {
        super(message, cause);
    }

    public EnergyZeroUnavailableException(String message) {
        super(message);
    }
}
