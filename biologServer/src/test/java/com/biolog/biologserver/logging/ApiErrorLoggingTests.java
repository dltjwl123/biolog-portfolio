package com.biolog.biologserver.logging;

import org.junit.jupiter.api.Test;

import java.io.PrintWriter;
import java.io.StringWriter;

import static org.assertj.core.api.Assertions.assertThat;

class ApiErrorLoggingTests {
    @Test
    void preservesTypesAndStacksWithoutMessagesIncludingCausesAndSuppressedExceptions() {
        IllegalArgumentException cause = new IllegalArgumentException("private-api-key");
        IllegalStateException failure = new IllegalStateException("private-email", cause);
        failure.addSuppressed(new RuntimeException("private-response-body"));

        Throwable safe = ApiErrorLogging.safeStackTrace(failure);
        StringWriter output = new StringWriter();
        safe.printStackTrace(new PrintWriter(output));

        assertThat(output.toString()).contains("java.lang.IllegalStateException", "Caused by:",
                        "java.lang.IllegalArgumentException", "Suppressed:", "java.lang.RuntimeException")
                .doesNotContain("private-api-key", "private-email", "private-response-body");
        assertThat(safe.getStackTrace()).isEqualTo(failure.getStackTrace());
        assertThat(safe.getCause().getStackTrace()).isEqualTo(cause.getStackTrace());
        assertThat(failure.getMessage()).isEqualTo("private-email");
    }

    @Test
    void boundsCyclicAndDeepCauseChains() {
        RuntimeException first = new RuntimeException("first");
        RuntimeException second = new RuntimeException("second", first);
        first.initCause(second);
        assertThat(ApiErrorLogging.safeStackTrace(first).getCause().getCause()).isNull();

        Throwable deep = new RuntimeException();
        for (int index = 0; index < 100; index++) {
            deep = new RuntimeException(deep);
        }
        Throwable safe = ApiErrorLogging.safeStackTrace(deep);
        int nodes = 0;
        while (safe != null) {
            nodes++;
            safe = safe.getCause();
        }
        assertThat(nodes).isEqualTo(32);
    }
}
