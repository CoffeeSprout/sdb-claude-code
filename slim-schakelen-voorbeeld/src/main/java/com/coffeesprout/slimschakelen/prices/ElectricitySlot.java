package com.coffeesprout.slimschakelen.prices;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

public record ElectricitySlot(
    OffsetDateTime start,
    OffsetDateTime end,
    BigDecimal pricePerKwh
) implements PriceSlot {}
