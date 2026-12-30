package com.biolog.biologserver.challenge.domain;

import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Component
public class MetricCalculatorRegistry {
    private final Map<String, MetricCalculator> calculatorsByType;

    public MetricCalculatorRegistry(List<MetricCalculator> calculators) {
        Map<String, MetricCalculator> indexed = new LinkedHashMap<>();
        for (MetricCalculator calculator : calculators) {
            MetricCalculator duplicate = indexed.put(calculator.type(), calculator);
            if (duplicate != null) {
                throw new IllegalStateException(
                        "중복된 지표 계산기 타입입니다: " + calculator.type()
                );
            }
        }
        calculatorsByType = Map.copyOf(indexed);
    }

    public MetricCalculator require(String type) {
        MetricCalculator calculator = calculatorsByType.get(type);
        if (calculator == null) {
            throw new IllegalStateException("지표 계산기를 찾을 수 없습니다: " + type);
        }
        return calculator;
    }

    public List<MetricCalculator> findByActivityType(String activityType) {
        return calculatorsByType.values().stream()
                .filter(calculator -> calculator.supportedActivityTypes().contains(activityType))
                .toList();
    }
}
