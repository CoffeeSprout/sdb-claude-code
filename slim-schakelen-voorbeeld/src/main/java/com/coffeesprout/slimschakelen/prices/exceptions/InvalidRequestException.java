package com.coffeesprout.slimschakelen.prices.exceptions;

public class InvalidRequestException extends RuntimeException {

    private final String errorId;

    public InvalidRequestException(String errorId, String message) {
        super(message);
        this.errorId = errorId;
    }

    public String errorId() {
        return errorId;
    }
}
