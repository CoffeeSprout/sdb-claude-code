package com.coffeesprout.slimschakelen.optimalwindow;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Produces;

import org.eclipse.microprofile.config.inject.ConfigProperty;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.Optional;

@ApplicationScoped
public class ClockProvider {

    private static final ZoneId AMSTERDAM = ZoneId.of("Europe/Amsterdam");

    @ConfigProperty(name = "slim-schakelen.clock.fixed-instant")
    Optional<String> fixedInstant;

    @Produces
    @ApplicationScoped
    public Clock clock() {
        if (fixedInstant.isPresent() && !fixedInstant.get().isBlank()) {
            return Clock.fixed(Instant.parse(fixedInstant.get()), AMSTERDAM);
        }
        return Clock.system(AMSTERDAM);
    }
}
