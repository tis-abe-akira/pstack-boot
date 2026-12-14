package com.example.todo.core.time;

import java.time.Clock;
import java.time.Duration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * The application's only source of "now". Code asks the injected {@link Clock}, never {@code Instant.now()},
 * so tests can fix time. Ticks are whole microseconds, the precision of the database timestamps, so a value
 * returned by a write equals the value read back later.
 */
@Configuration(proxyBeanMethods = false)
public class ClockConfig {

    static final Duration TICK = Duration.ofNanos(1_000);

    @Bean
    public Clock clock() {
        return Clock.tick(Clock.systemUTC(), TICK);
    }
}
