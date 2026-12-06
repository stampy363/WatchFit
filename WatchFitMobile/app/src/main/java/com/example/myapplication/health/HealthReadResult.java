package com.example.myapplication.health;

import java.util.List;

public final class HealthReadResult {
    private final List<HealthMetric> metrics;
    private final List<String> sources;
    private final String from;
    private final String to;

    public HealthReadResult(List<HealthMetric> metrics, List<String> sources,
                            String from, String to) {
        this.metrics = metrics;
        this.sources = sources;
        this.from = from;
        this.to = to;
    }

    public List<HealthMetric> getMetrics() { return metrics; }
    public List<String> getSources() { return sources; }
    public String getFrom() { return from; }
    public String getTo() { return to; }
}
