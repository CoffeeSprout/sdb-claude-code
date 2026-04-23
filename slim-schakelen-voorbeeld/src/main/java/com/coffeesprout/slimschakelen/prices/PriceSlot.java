package com.coffeesprout.slimschakelen.prices;

import java.time.OffsetDateTime;

public sealed interface PriceSlot permits ElectricitySlot, GasSlot {
    OffsetDateTime start();
    OffsetDateTime end();
}
