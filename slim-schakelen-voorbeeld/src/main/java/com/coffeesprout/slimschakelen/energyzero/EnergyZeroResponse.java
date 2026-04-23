package com.coffeesprout.slimschakelen.energyzero;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public record EnergyZeroResponse(
    @JsonProperty("Prices") List<EnergyZeroPrice> prices,
    int intervalType,
    Instant fromDate,
    Instant tillDate,
    BigDecimal average
) {}
