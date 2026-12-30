package com.biolog.biologserver.challenge.domain;

import java.util.Set;

public interface MetricCalculator {
    String type();

    Set<String> supportedActivityTypes();

    long calculate(Integer userId);
}
