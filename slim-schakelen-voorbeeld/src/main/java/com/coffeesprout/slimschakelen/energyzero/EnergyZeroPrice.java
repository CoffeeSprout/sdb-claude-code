package com.coffeesprout.slimschakelen.energyzero;

import java.math.BigDecimal;
import java.time.Instant;

public record EnergyZeroPrice(
    Instant readingDate,
    BigDecimal price
) {}
