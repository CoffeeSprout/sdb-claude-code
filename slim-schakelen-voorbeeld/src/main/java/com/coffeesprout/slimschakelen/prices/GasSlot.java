package com.coffeesprout.slimschakelen.prices;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

public record GasSlot(
    OffsetDateTime start,
    OffsetDateTime end,
    BigDecimal pricePerM3
) implements PriceSlot {}
