package com.biolog.biologserver.logging;

import jakarta.servlet.http.HttpServletRequest;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;

/** Shares handled exceptions with the request filter without logging them twice. */
public final class ApiErrorLogging {
    private static final String FAILURE_ATTRIBUTE = ApiErrorLogging.class.getName() + ".failure";
    private static final int MAX_EXCEPTION_NODES = 32;

    private ApiErrorLogging() {
    }

    public static void record(HttpServletRequest request, Throwable failure) {
        request.setAttribute(FAILURE_ATTRIBUTE, failure);
    }

    static Throwable failure(HttpServletRequest request) {
        Object failure = request.getAttribute(FAILURE_ATTRIBUTE);
        return failure instanceof Throwable throwable ? throwable : null;
    }

    /** Exception messages may contain SQL values, response bodies or URLs with API keys. */
    static Throwable safeStackTrace(Throwable failure) {
        Set<Throwable> visited = Collections.newSetFromMap(new IdentityHashMap<>());
        return copyStackTrace(failure, visited);
    }

    private static Throwable copyStackTrace(Throwable failure, Set<Throwable> visited) {
        if (failure == null || visited.size() >= MAX_EXCEPTION_NODES || !visited.add(failure)) {
            return null;
        }
        Throwable safe = new SanitizedException(failure.getClass().getName());
        safe.setStackTrace(failure.getStackTrace());
        Throwable cause = copyStackTrace(failure.getCause(), visited);
        if (cause != null) {
            safe.initCause(cause);
        }
        for (Throwable suppressed : failure.getSuppressed()) {
            Throwable safeSuppressed = copyStackTrace(suppressed, visited);
            if (safeSuppressed != null) {
                safe.addSuppressed(safeSuppressed);
            }
        }
        return safe;
    }

    private static final class SanitizedException extends RuntimeException {
        private SanitizedException(String exceptionType) {
            super(exceptionType + ": [message omitted]");
        }

        @Override
        public String toString() {
            return getMessage();
        }
    }
}
