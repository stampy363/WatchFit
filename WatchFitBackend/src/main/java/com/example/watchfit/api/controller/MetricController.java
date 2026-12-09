package com.example.watchfit.api.controller;

import com.example.watchfit.api.dto.SyncBatchRequest;
import com.example.watchfit.api.entity.HealthMetricEntity;
import com.example.watchfit.api.repository.HealthMetricRepository;
import com.example.watchfit.api.service.MetricService;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/v1")
public class MetricController {

    private final MetricService service;
    private final HealthMetricRepository repository;

    public MetricController(
        MetricService service,
        HealthMetricRepository repository
    ) {
        this.service = service;
        this.repository = repository;
    }

    @PostMapping("/metrics/batch")
    public Map<String, Object> upload(
        Authentication authentication,
        @Valid @RequestBody SyncBatchRequest request
    ) {
        String authenticatedProfileId =
            (String) authentication.getPrincipal();

        return service.saveBatch(authenticatedProfileId, request);
    }

    @GetMapping("/metrics")
    public List<Map<String, Object>> list(
        Authentication authentication,
        @RequestParam(required = false) String type,
        @RequestParam(required = false)
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
        Instant from,
        @RequestParam(required = false)
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
        Instant to
    ) {
        String authenticatedProfileId =
            (String) authentication.getPrincipal();

        Instant effectiveTo = to == null ? Instant.now() : to;
        Instant effectiveFrom = from == null
            ? effectiveTo.minus(30, ChronoUnit.DAYS)
            : from;

        List<HealthMetricEntity> rows = repository
            .findByProfileIdAndMeasuredAtBetweenOrderByMeasuredAtDesc(
                authenticatedProfileId,
                effectiveFrom,
                effectiveTo
            );

        return rows.stream()
            .filter(row ->
                type == null ||
                type.isBlank() ||
                row.getType().equalsIgnoreCase(type)
            )
            .limit(500)
            .map(this::toMap)
            .collect(Collectors.toList());
    }

    @GetMapping("/metrics/summary")
    public Map<String, Object> summary(
        Authentication authentication,
        @RequestParam(required = false)
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
        Instant from,
        @RequestParam(required = false)
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
        Instant to
    ) {
        String authenticatedProfileId =
            (String) authentication.getPrincipal();

        Instant end = to == null ? Instant.now() : to;
        Instant start = from == null
            ? end.truncatedTo(ChronoUnit.DAYS)
            : from;

        List<HealthMetricEntity> rows = repository
            .findByProfileIdAndMeasuredAtBetweenOrderByMeasuredAtDesc(
                authenticatedProfileId,
                start,
                end
            );

        Map<String, List<HealthMetricEntity>> grouped =
            rows.stream().collect(
                Collectors.groupingBy(HealthMetricEntity::getType)
            );

        Map<String, Object> result = new LinkedHashMap<>();

        result.put("profileId", authenticatedProfileId);
        result.put("from", start);
        result.put("to", end);
        result.put("steps", sum(grouped.get("steps")));
        result.put("heartRateLatestBpm", latest(grouped.get("heart_rate")));
        result.put("heartRateAverageBpm", average(grouped.get("heart_rate")));
        result.put("spo2LatestPercent", latest(grouped.get("spo2")));
        result.put("sleepMinutes", sum(grouped.get("sleep_minutes")));
        result.put("workoutMinutes", sum(grouped.get("workout_minutes")));
        result.put("workoutSessions", count(grouped.get("workout_minutes")));
        result.put("records", rows.size());

        return result;
    }

    private Map<String, Object> toMap(HealthMetricEntity row) {
        Map<String, Object> map = new LinkedHashMap<>();

        map.put("id", row.getId());
        map.put("profileId", row.getProfileId());
        map.put("type", row.getType());
        map.put("value", row.getValue());
        map.put("unit", row.getUnit());
        map.put("measuredAt", row.getMeasuredAt());
        map.put("startAt", row.getStartAt());
        map.put("sourcePackage", row.getSourcePackage());
        map.put("sourceRecordId", row.getSourceRecordId());
        map.put("label", row.getLabel());

        return map;
    }

    private BigDecimal sum(List<HealthMetricEntity> rows) {
        if (rows == null || rows.isEmpty()) {
            return BigDecimal.ZERO;
        }

        return rows.stream()
            .map(HealthMetricEntity::getValue)
            .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private BigDecimal latest(List<HealthMetricEntity> rows) {
        return rows == null || rows.isEmpty()
            ? null
            : rows.get(0).getValue();
    }

    private BigDecimal average(List<HealthMetricEntity> rows) {
        if (rows == null || rows.isEmpty()) {
            return null;
        }

        BigDecimal total = sum(rows);

        return total.divide(
            BigDecimal.valueOf(rows.size()),
            2,
            java.math.RoundingMode.HALF_UP
        );
    }

    private long count(List<HealthMetricEntity> rows) {
        return rows == null ? 0L : rows.size();
    }
}
