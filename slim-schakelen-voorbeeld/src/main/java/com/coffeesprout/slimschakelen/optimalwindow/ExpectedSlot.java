package com.coffeesprout.slimschakelen.optimalwindow;

import com.coffeesprout.slimschakelen.prices.PriceSlot;

import java.time.OffsetDateTime;

/** An expected position on the slot grid; {@code actual} is null if the slot is missing. */
record ExpectedSlot(OffsetDateTime start, OffsetDateTime end, PriceSlot actual) {}
