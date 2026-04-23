package com.coffeesprout.slimschakelen.prices;

import java.util.List;

public record PricesResponse(
    List<PriceSlot> prices,
    boolean partial
) {}
