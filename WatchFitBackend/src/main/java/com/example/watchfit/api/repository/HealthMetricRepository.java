package com.example.watchfit.api.repository;

import com.example.watchfit.api.entity.HealthMetricEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface HealthMetricRepository extends JpaRepository<HealthMetricEntity, Long> {
    Optional<HealthMetricEntity> findByProfileIdAndExternalId(String profileId, String externalId);

    List<HealthMetricEntity> findByProfileIdAndMeasuredAtBetweenOrderByMeasuredAtDesc(
            String profileId, Instant from, Instant to);
}
