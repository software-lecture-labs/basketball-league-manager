package com.basketballleague.config;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Produces;
import java.time.Clock;

/**
 * Provides the application {@link Clock} so services never call static {@code now()} methods directly (ADR-0001).
 */
@ApplicationScoped
public class ClockConfig {

    @Produces
    @ApplicationScoped
    public Clock systemClock() {
        return Clock.systemUTC();
    }
}
