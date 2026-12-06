package com.example.watchfit.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.Instant;

public record MetricRequest(
        @NotBlank @Size(max = 60) String type,
        @NotNull BigDecimal value,
        @NotBlank @Size(max = 30) String unit,
        @NotNull Instant measuredAt,
        Instant startAt,
        @Size(max = 200) String sourcePackage,
        @NotBlank @Size(max = 200) String sourceRecordId,
        @Size(max = 160) String label
) { }
