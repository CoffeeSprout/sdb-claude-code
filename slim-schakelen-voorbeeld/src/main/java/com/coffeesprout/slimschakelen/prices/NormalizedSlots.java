package com.coffeesprout.slimschakelen.prices;

import java.time.Duration;
import java.util.List;

public record NormalizedSlots(List<PriceSlot> slots, boolean partial, Duration slotDuration) {}
