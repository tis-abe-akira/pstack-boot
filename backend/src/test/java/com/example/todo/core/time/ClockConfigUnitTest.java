package com.example.todo.core.time;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;

class ClockConfigUnitTest {

    private final Clock clock = new ClockConfig().clock();

    @Test
    void runsOnUtc() {
        assertThat(clock.getZone()).isEqualTo(ZoneOffset.UTC);
    }

    @Test
    void ticksInWholeMicroseconds() {
        assertThat(clock.instant().getNano() % 1_000).isZero();
    }
}
