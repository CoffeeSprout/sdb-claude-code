package com.coffeesprout.slimschakelen.optimalwindow;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

public record OptimalWindowSlot(
    OffsetDateTime start,
    OffsetDateTime end,
    BigDecimal price
) {}
