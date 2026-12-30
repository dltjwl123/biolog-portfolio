package com.biolog.biologserver.challenge.domain;

import com.biolog.biologserver.challenge.config.ChallengeCatalog;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Enumerated;
import jakarta.persistence.EnumType;
import jakarta.persistence.FetchType;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.time.Instant;

@Entity
@Table(
        name = "challenge_definitions",
        indexes = {
                @Index(name = "idx_challenge_definition_metric", columnList = "metric_code, active"),
                @Index(name = "idx_challenge_definition_catalog", columnList = "active, catalog_order")
        }
)
public class ChallengeDefinition {
    @Id
    @Column(name = "challenge_code", length = 64)
    private String challengeCode;

    @Column(name = "category_code", nullable = false, length = 64)
    private String categoryCode;

    @Column(nullable = false)
    private int tier;

    @Enumerated(EnumType.STRING)
    @Column(name = "evaluation_mode", nullable = false, length = 32)
    private ChallengeEvaluationMode evaluationMode;

    @Column(name = "evaluator_type", nullable = false, length = 64)
    private String evaluatorType;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(
            name = "metric_code",
            foreignKey = @ForeignKey(name = "fk_challenge_definition_metric")
    )
    private MetricDefinition metricDefinition;

    @Column(name = "target_value")
    private Long targetValue;

    @Column(name = "config_json", nullable = false, length = 4_000)
    private String configJson;

    @Column(nullable = false, length = 128)
    private String title;

    @Column(nullable = false, length = 500)
    private String description;

    @Column(name = "badge_icon", nullable = false, length = 32)
    private String badgeIcon;

    @Column(nullable = false)
    private boolean active;

    @Column(name = "catalog_order", nullable = false)
    private int catalogOrder;

    @Column(name = "definition_version", nullable = false)
    private int definitionVersion;

    @Column(name = "starts_at")
    private Instant startsAt;

    @Column(name = "ends_at")
    private Instant endsAt;

    protected ChallengeDefinition() {
    }

    public static ChallengeDefinition create(
            ChallengeCatalog.Challenge item,
            MetricDefinition metricDefinition
    ) {
        ChallengeDefinition definition = new ChallengeDefinition();
        definition.challengeCode = item.code();
        definition.synchronize(item, metricDefinition);
        return definition;
    }

    public void synchronize(
            ChallengeCatalog.Challenge item,
            MetricDefinition metricDefinition
    ) {
        categoryCode = item.category();
        tier = item.tier();
        evaluationMode = item.evaluationMode();
        evaluatorType = item.evaluatorType();
        this.metricDefinition = metricDefinition;
        targetValue = item.targetValue();
        configJson = item.configJson();
        title = item.title();
        description = item.description();
        badgeIcon = item.badgeIcon();
        active = item.active();
        catalogOrder = item.catalogOrder();
        definitionVersion = item.definitionVersion();
    }

    public boolean isActiveAt(Instant instant) {
        return active
                && (startsAt == null || !instant.isBefore(startsAt))
                && (endsAt == null || instant.isBefore(endsAt));
    }

    public String getChallengeCode() { return challengeCode; }
    public String getCategoryCode() { return categoryCode; }
    public int getTier() { return tier; }
    public ChallengeEvaluationMode getEvaluationMode() { return evaluationMode; }
    public String getEvaluatorType() { return evaluatorType; }
    public String getMetricCode() {
        return metricDefinition == null ? null : metricDefinition.getMetricCode();
    }
    public Long getTargetValue() { return targetValue; }
    public String getConfigJson() { return configJson; }
    public String getTitle() { return title; }
    public String getDescription() { return description; }
    public String getBadgeIcon() { return badgeIcon; }
    public int getCatalogOrder() { return catalogOrder; }
    public int getDefinitionVersion() { return definitionVersion; }
}
