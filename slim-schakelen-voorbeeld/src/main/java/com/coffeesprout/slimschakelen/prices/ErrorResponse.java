package com.coffeesprout.slimschakelen.prices;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.time.OffsetDateTime;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record ErrorResponse(String error, String message, OffsetDateTime knownUntil) {

    public ErrorResponse(String error, String message) {
        this(error, message, null);
    }
}
