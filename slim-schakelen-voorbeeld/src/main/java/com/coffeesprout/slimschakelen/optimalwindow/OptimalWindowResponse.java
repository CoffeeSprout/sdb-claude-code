package com.coffeesprout.slimschakelen.optimalwindow;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;

public record OptimalWindowResponse(
    OffsetDateTime startTime,
    OffsetDateTime endTime,
    BigDecimal averagePrice,
    BigDecimal worstAveragePrice,
    BigDecimal savingsVsWorst,
    List<OptimalWindowSlot> pricesPerSlot,
    boolean partial
) {}
