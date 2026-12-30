package com.biolog.biologserver.challenge.repository;

import com.biolog.biologserver.challenge.domain.MetricDefinition;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface MetricDefinitionRepository extends JpaRepository<MetricDefinition, String> {
    List<MetricDefinition> findAllByActiveTrue();
}
