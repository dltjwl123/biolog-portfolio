package com.biolog.biologserver.logging;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import java.lang.management.ManagementFactory;
import java.lang.management.MemoryUsage;

@Component
public class JvmMemoryDiagnostics {
    private static final Logger log = LoggerFactory.getLogger(JvmMemoryDiagnostics.class);

    @EventListener(ApplicationReadyEvent.class)
    public void logStartupHeap() {
        MemoryUsage heap = heapUsage();
        log.info("jvm_memory event=startup javaVersion={} heapUsedBytes={} heapCommittedBytes={} heapMaxBytes={}",
                Runtime.version(), heap.getUsed(), heap.getCommitted(), heap.getMax());
    }

    public static MemoryUsage heapUsage() {
        return ManagementFactory.getMemoryMXBean().getHeapMemoryUsage();
    }
}
