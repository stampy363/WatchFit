package com.example.watchfit.api.entity;

import jakarta.persistence.*;

import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(
        name = "health_metrics",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_health_metric_profile_external",
                columnNames = {"profile_id", "external_id"}
        ),
        indexes = {
                @Index(name = "ix_health_metric_profile_time", columnList = "profile_id, measured_at"),
                @Index(name = "ix_health_metric_type_time", columnList = "metric_type, measured_at")
        }
)
public class HealthMetricEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "profile_id", nullable = false, length = 80)
    private String profileId;

    @Column(name = "external_id", nullable = false, length = 64)
    private String externalId;

    @Column(name = "metric_type", nullable = false, length = 60)
    private String type;

    // BigDecimal + NUMERIC avoids Hibernate's FLOAT/scale mapping conflict.
    @Column(name = "metric_value", nullable = false, precision = 20, scale = 6)
    private BigDecimal value;

    @Column(name = "unit", nullable = false, length = 30)
    private String unit;

    @Column(name = "measured_at", nullable = false)
    private Instant measuredAt;

    @Column(name = "start_at")
    private Instant startAt;

    @Column(name = "source_package", length = 200)
    private String sourcePackage;

    @Column(name = "source_record_id", length = 200)
    private String sourceRecordId;

    @Column(name = "label", length = 160)
    private String label;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @PrePersist
    void onCreate() {
        if (createdAt == null) createdAt = Instant.now();
    }

    public Long getId() { return id; }
    public String getProfileId() { return profileId; }
    public void setProfileId(String profileId) { this.profileId = profileId; }
    public String getExternalId() { return externalId; }
    public void setExternalId(String externalId) { this.externalId = externalId; }
    public String getType() { return type; }
    public void setType(String type) { this.type = type; }
    public BigDecimal getValue() { return value; }
    public void setValue(BigDecimal value) { this.value = value; }
    public String getUnit() { return unit; }
    public void setUnit(String unit) { this.unit = unit; }
    public Instant getMeasuredAt() { return measuredAt; }
    public void setMeasuredAt(Instant measuredAt) { this.measuredAt = measuredAt; }
    public Instant getStartAt() { return startAt; }
    public void setStartAt(Instant startAt) { this.startAt = startAt; }
    public String getSourcePackage() { return sourcePackage; }
    public void setSourcePackage(String sourcePackage) { this.sourcePackage = sourcePackage; }
    public String getSourceRecordId() { return sourceRecordId; }
    public void setSourceRecordId(String sourceRecordId) { this.sourceRecordId = sourceRecordId; }
    public String getLabel() { return label; }
    public void setLabel(String label) { this.label = label; }
    public Instant getCreatedAt() { return createdAt; }
}
