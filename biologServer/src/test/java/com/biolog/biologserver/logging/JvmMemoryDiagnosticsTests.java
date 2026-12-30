package com.biolog.biologserver.logging;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

import java.lang.management.MemoryUsage;

import static org.assertj.core.api.Assertions.assertThat;

@ExtendWith(OutputCaptureExtension.class)
class JvmMemoryDiagnosticsTests {
    @Test
    void recordsActualStartupHeapWithoutJvmArgumentsOrEnvironment(CapturedOutput output) {
        new JvmMemoryDiagnostics().logStartupHeap();

        MemoryUsage heap = JvmMemoryDiagnostics.heapUsage();
        assertThat(heap.getUsed()).isPositive();
        assertThat(heap.getCommitted()).isGreaterThanOrEqualTo(heap.getUsed());
        assertThat(output).contains("jvm_memory event=startup", "javaVersion=" + Runtime.version(),
                "heapUsedBytes=", "heapCommittedBytes=", "heapMaxBytes=" + heap.getMax());
        assertThat(output).doesNotContain("JAVA_TOOL_OPTIONS", "password", "token", "user.home");
    }
}
