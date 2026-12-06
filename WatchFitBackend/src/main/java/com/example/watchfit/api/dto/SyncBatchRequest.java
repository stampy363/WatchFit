package com.example.watchfit.api.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.List;

public record SyncBatchRequest(
        @NotBlank @Size(max = 80) String profileId,
        @NotBlank @Size(max = 120) String deviceName,
        @NotBlank @Size(max = 80) String sourceSystem,
        @NotNull Instant syncedAt,
        @NotEmpty @Valid List<MetricRequest> metrics
) { }
