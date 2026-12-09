
package com.example.watchfit.api.service;

import com.example.watchfit.api.dto.MetricRequest;
import com.example.watchfit.api.dto.SyncBatchRequest;
import com.example.watchfit.api.entity.HealthMetricEntity;
import com.example.watchfit.api.repository.HealthMetricRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.*;

@Service
public class MetricService {

    private final HealthMetricRepository repository;

    public MetricService(HealthMetricRepository repository) {
        this.repository = repository;
    }

    @Transactional
    public Map<String, Object> saveBatch(
        String authenticatedProfileId,
        SyncBatchRequest request
    ) {
        int inserted = 0;
        int updated = 0;
        int duplicates = 0;

        List<Long> ids = new ArrayList<>();

        for (MetricRequest metric : request.metrics()) {

            String source = metric.sourcePackage() == null
                ? "unknown"
                : metric.sourcePackage();

            String externalId = sha256(
                source + "|" + metric.type() + "|" +
                metric.sourceRecordId()
            );

            Instant measuredAt = normalizeTime(metric.measuredAt());
            Instant startAt = normalizeTime(metric.startAt());

            Optional<HealthMetricEntity> existing =
                repository.findByProfileIdAndExternalId(
                    authenticatedProfileId,
                    externalId
                );

            if (existing.isPresent()) {

                HealthMetricEntity entity = existing.get();

                boolean unchanged =
                    entity.getValue().compareTo(metric.value()) == 0
                    && Objects.equals(entity.getUnit(), metric.unit())
                    && Objects.equals(
                        normalizeTime(entity.getMeasuredAt()),
                        measuredAt
                    )
                    && Objects.equals(
                        normalizeTime(entity.getStartAt()),
                        startAt
                    )
                    && Objects.equals(entity.getLabel(), metric.label());

                if (unchanged) {
                    duplicates++;
                    continue;
                }

                entity.setValue(metric.value());
                entity.setUnit(metric.unit());
                entity.setMeasuredAt(measuredAt);
                entity.setStartAt(startAt);
                entity.setSourcePackage(metric.sourcePackage());
                entity.setSourceRecordId(metric.sourceRecordId());
                entity.setLabel(metric.label());

                repository.save(entity);

                ids.add(entity.getId());
                updated++;

                continue;
            }

            HealthMetricEntity entity = new HealthMetricEntity();

            // Never use the profileId supplied by the mobile application.
            entity.setProfileId(authenticatedProfileId);

            entity.setExternalId(externalId);
            entity.setType(metric.type());
            entity.setValue(metric.value());
            entity.setUnit(metric.unit());
            entity.setMeasuredAt(measuredAt);
            entity.setStartAt(startAt);
            entity.setSourcePackage(metric.sourcePackage());
            entity.setSourceRecordId(metric.sourceRecordId());
            entity.setLabel(metric.label());

            ids.add(repository.save(entity).getId());
            inserted++;
        }

        Map<String, Object> response = new LinkedHashMap<>();

        response.put("profileId", authenticatedProfileId);
        response.put("deviceName", request.deviceName());
        response.put("sourceSystem", request.sourceSystem());
        response.put("syncedAt", request.syncedAt());
        response.put("received", request.metrics().size());
        response.put("inserted", inserted);
        response.put("updated", updated);
        response.put("duplicates", duplicates);
        response.put("ids", ids);

        return response;
    }

    private Instant normalizeTime(Instant value) {
        return value == null
            ? null
            : value.truncatedTo(ChronoUnit.MICROS);
    }

    private String sha256(String value) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                .digest(value.getBytes(StandardCharsets.UTF_8));

            return HexFormat.of().formatHex(digest);

        } catch (Exception e) {
            throw new IllegalStateException(
                "SHA-256 is unavailable",
                e
            );
        }
    }
}
