package com.biolog.biologserver.identification.localization;

import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class InaturalistRequestGateTests {
    @Test
    void spacesRequestStartsOneSecondApart() {
        AtomicLong nanoTime = new AtomicLong();
        InaturalistRequestGate gate = new InaturalistRequestGate(
                nanoTime::get,
                nanoTime::addAndGet
        );
        List<Long> requestStarts = new CopyOnWriteArrayList<>();
        long deadline = Duration.ofSeconds(6).toNanos();

        for (int index = 0; index < 5; index++) {
            assertTrue(gate.awaitPermit(deadline));
            requestStarts.add(nanoTime.get());
        }

        assertEquals(List.of(
                Duration.ZERO.toNanos(),
                Duration.ofSeconds(1).toNanos(),
                Duration.ofSeconds(2).toNanos(),
                Duration.ofSeconds(3).toNanos(),
                Duration.ofSeconds(4).toNanos()
        ), requestStarts);
    }

    @Test
    void rejectsPermitThatWouldStartAfterDeadline() {
        AtomicLong nanoTime = new AtomicLong();
        InaturalistRequestGate gate = new InaturalistRequestGate(
                nanoTime::get,
                nanoTime::addAndGet
        );

        assertTrue(gate.awaitPermit(Duration.ofSeconds(1).toNanos()));
        assertFalse(gate.awaitPermit(Duration.ofMillis(500).toNanos()));
    }
}
