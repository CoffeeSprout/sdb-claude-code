package com.coffeesprout.slimschakelen.prices;

import com.coffeesprout.slimschakelen.prices.exceptions.InvalidRequestException;

import java.util.Locale;

public enum UsageType {
    ELECTRICITY(1, "pricePerKwh"),
    GAS(4, "pricePerM3");

    private final int upstreamCode;
    private final String priceFieldName;

    UsageType(int upstreamCode, String priceFieldName) {
        this.upstreamCode = upstreamCode;
        this.priceFieldName = priceFieldName;
    }

    public int upstreamCode() {
        return upstreamCode;
    }

    public String priceFieldName() {
        return priceFieldName;
    }

    public static UsageType fromParam(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new InvalidRequestException(
                "missing_parameter",
                "Required query parameter 'usageType' is missing");
        }
        return switch (raw.trim().toLowerCase(Locale.ROOT)) {
            case "electricity" -> ELECTRICITY;
            case "gas"         -> GAS;
            default            -> throw new InvalidRequestException(
                "invalid_usage_type",
                "usageType must be 'electricity' or 'gas'");
        };
    }
}
