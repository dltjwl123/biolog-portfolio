package com.biolog.biologserver.challenge.domain;

import com.biolog.biologserver.challenge.config.ChallengeCatalog;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "metric_definitions")
public class MetricDefinition {
    @Id
    @Column(name = "metric_code", length = 64)
    private String metricCode;

    @Column(name = "calculator_type", nullable = false, length = 64)
    private String calculatorType;

    @Column(name = "config_json", nullable = false, length = 4_000)
    private String configJson;

    @Column(nullable = false)
    private boolean active;

    protected MetricDefinition() {
    }

    public static MetricDefinition create(ChallengeCatalog.Metric item) {
        MetricDefinition definition = new MetricDefinition();
        definition.metricCode = item.code();
        definition.synchronize(item);
        return definition;
    }

    public void synchronize(ChallengeCatalog.Metric item) {
        calculatorType = item.calculatorType();
        configJson = item.configJson();
        active = item.active();
    }

    public String getMetricCode() { return metricCode; }
    public String getCalculatorType() { return calculatorType; }
    public String getConfigJson() { return configJson; }
    public boolean isActive() { return active; }
}
