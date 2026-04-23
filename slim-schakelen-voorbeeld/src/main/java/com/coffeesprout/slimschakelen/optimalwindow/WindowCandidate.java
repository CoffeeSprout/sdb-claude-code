package com.coffeesprout.slimschakelen.optimalwindow;

import java.math.BigDecimal;
import java.util.List;

record WindowCandidate(
    int startIdx,
    BigDecimal avg,
    int present,
    List<OptimalWindowSlot> presentSlots
) {}
