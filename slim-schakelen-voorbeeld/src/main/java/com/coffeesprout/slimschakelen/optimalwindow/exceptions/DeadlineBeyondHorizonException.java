package com.coffeesprout.slimschakelen.optimalwindow.exceptions;

import java.time.OffsetDateTime;

public class DeadlineBeyondHorizonException extends RuntimeException {

    private final OffsetDateTime knownUntil;

    public DeadlineBeyondHorizonException(OffsetDateTime knownUntil) {
        super("Requested deadline is beyond the available price horizon (knownUntil=" + knownUntil + ")");
        this.knownUntil = knownUntil;
    }

    public OffsetDateTime knownUntil() {
        return knownUntil;
    }
}
