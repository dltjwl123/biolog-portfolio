package com.biolog.biologserver.identification.localization;

import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.LongSupplier;

@Component
public class InaturalistRequestGate {
    private static final long REQUEST_INTERVAL_NANOS = Duration.ofSeconds(1).toNanos();

    private final ReentrantLock lock = new ReentrantLock(true);
    private final LongSupplier nanoTime;
    private final Sleeper sleeper;
    private long nextRequestStartNanos;

    public InaturalistRequestGate() {
        this(System::nanoTime, TimeUnit.NANOSECONDS::sleep);
    }

    InaturalistRequestGate(LongSupplier nanoTime, Sleeper sleeper) {
        this.nanoTime = nanoTime;
        this.sleeper = sleeper;
    }

    public boolean awaitPermit(long deadlineNanos) {
        long remainingNanos = deadlineNanos - nanoTime.getAsLong();
        if (remainingNanos <= 0) {
            return false;
        }

        try {
            if (!lock.tryLock(remainingNanos, TimeUnit.NANOSECONDS)) {
                return false;
            }
            try {
                long now = nanoTime.getAsLong();
                long waitNanos = Math.max(0, nextRequestStartNanos - now);
                if (waitNanos > deadlineNanos - now) {
                    return false;
                }
                if (waitNanos > 0) {
                    sleeper.sleep(waitNanos);
                    now = nanoTime.getAsLong();
                }
                if (now > deadlineNanos) {
                    return false;
                }
                nextRequestStartNanos = now + REQUEST_INTERVAL_NANOS;
                return true;
            } finally {
                lock.unlock();
            }
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            return false;
        }
    }

    @FunctionalInterface
    interface Sleeper {
        void sleep(long nanos) throws InterruptedException;
    }
}
