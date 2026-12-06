package com.example.myapplication.health;

/** One normalized Health Connect measurement ready for upload. */
public final class HealthMetric {
    private final String type;
    private final double value;
    private final String unit;
    private final String measuredAt;
    private final String startAt;
    private final String sourcePackage;
    private final String sourceRecordId;
    private final String label;

    public HealthMetric(String type, double value, String unit, String measuredAt,
                        String startAt, String sourcePackage, String sourceRecordId,
                        String label) {
        this.type = type;
        this.value = value;
        this.unit = unit;
        this.measuredAt = measuredAt;
        this.startAt = startAt;
        this.sourcePackage = sourcePackage;
        this.sourceRecordId = sourceRecordId;
        this.label = label;
    }

    public String getType() { return type; }
    public double getValue() { return value; }
    public String getUnit() { return unit; }
    public String getMeasuredAt() { return measuredAt; }
    public String getStartAt() { return startAt; }
    public String getSourcePackage() { return sourcePackage; }
    public String getSourceRecordId() { return sourceRecordId; }
    public String getLabel() { return label; }
}
