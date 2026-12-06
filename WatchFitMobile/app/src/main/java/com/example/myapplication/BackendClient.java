package com.example.myapplication;

import android.os.Handler;
import android.os.Looper;

import com.example.myapplication.health.HealthMetric;
import com.example.myapplication.health.HealthReadResult;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class BackendClient {
    public interface MessageCallback {
        void onComplete(String message);
        void onError(String message);
    }

    public interface JsonCallback {
        void onComplete(JSONObject result);
        void onError(String message);
    }

    public interface DashboardCallback {
        void onComplete(JSONObject summary, JSONArray metrics);
        void onError(String message);
    }

    private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor();
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    private BackendClient() { }

    public static void checkHealth(String baseUrl, JsonCallback callback) {
        EXECUTOR.execute(() -> {
            try {
                JSONObject result = requestJson(baseUrl, "/api/health", null, null);
                MAIN.post(() -> callback.onComplete(result));
            } catch (Exception e) {
                MAIN.post(() -> callback.onError(errorMessage(e)));
            }
        });
    }

    public static void upload(String baseUrl, String apiKey,
                              HealthReadResult result, MessageCallback callback) {
        EXECUTOR.execute(() -> {
            try {
                JSONObject payload = new JSONObject();
                payload.put("profileId", "default");
                payload.put("deviceName", "Amazfit Pace A1612 via Zepp / Health Connect");
                payload.put("sourceSystem", "Health Connect");
                payload.put("syncedAt", Instant.now().toString());
                payload.put("metrics", toJson(result));

                JSONObject response = requestJson(baseUrl, "/api/v1/metrics/batch", apiKey, payload);
                String message = "Принято: " + response.optInt("received", 0)
                        + "\nДобавлено в БД: " + response.optInt("inserted", 0)
                        + "\nОбновлено: " + response.optInt("updated", 0)
                        + "\nБез изменений: " + response.optInt("duplicates", 0);
                MAIN.post(() -> callback.onComplete(message));
            } catch (Exception e) {
                MAIN.post(() -> callback.onError(errorMessage(e)));
            }
        });
    }

    public static void loadDashboard(String baseUrl, String apiKey, DashboardCallback callback) {
        EXECUTOR.execute(() -> {
            try {
                String profile = URLEncoder.encode("default", StandardCharsets.UTF_8.name());
                String from = URLEncoder.encode(
                        LocalDate.now().atStartOfDay(ZoneId.systemDefault()).toInstant().toString(),
                        StandardCharsets.UTF_8.name());
                String to = URLEncoder.encode(Instant.now().toString(), StandardCharsets.UTF_8.name());
                JSONObject summary = requestJson(baseUrl,
                        "/api/v1/metrics/summary?profileId=" + profile + "&from=" + from + "&to=" + to,
                        apiKey, null);
                JSONArray metrics = requestArray(baseUrl,
                        "/api/v1/metrics?profileId=" + profile, apiKey);
                MAIN.post(() -> callback.onComplete(summary, metrics));
            } catch (Exception e) {
                MAIN.post(() -> callback.onError(errorMessage(e)));
            }
        });
    }

    private static JSONObject requestJson(String baseUrl, String path,
                                          String apiKey, JSONObject body) throws Exception {
        HttpURLConnection connection = open(baseUrl, path, apiKey, body);
        try {
            int code = connection.getResponseCode();
            String response = readFully(code >= 200 && code < 300
                    ? connection.getInputStream() : connection.getErrorStream());
            if (code < 200 || code >= 300) {
                throw new IllegalStateException("HTTP " + code + ": " + response);
            }
            return new JSONObject(response);
        } finally {
            connection.disconnect();
        }
    }

    private static JSONArray requestArray(String baseUrl, String path,
                                          String apiKey) throws Exception {
        HttpURLConnection connection = open(baseUrl, path, apiKey, null);
        try {
            int code = connection.getResponseCode();
            String response = readFully(code >= 200 && code < 300
                    ? connection.getInputStream() : connection.getErrorStream());
            if (code < 200 || code >= 300) {
                throw new IllegalStateException("HTTP " + code + ": " + response);
            }
            return new JSONArray(response);
        } finally {
            connection.disconnect();
        }
    }

    private static HttpURLConnection open(String baseUrl, String path,
                                          String apiKey, JSONObject body) throws Exception {
        String normalizedBase = baseUrl.trim().replaceAll("/+$", "");
        if (!(normalizedBase.startsWith("http://") || normalizedBase.startsWith("https://"))) {
            throw new IllegalArgumentException("Адрес должен начинаться с http:// или https://");
        }
        URL url = new URL(normalizedBase + path);
        HttpURLConnection connection = (HttpURLConnection) url.openConnection();
        connection.setConnectTimeout(7000);
        connection.setReadTimeout(15000);
        connection.setRequestProperty("Accept", "application/json");
        if (apiKey != null && !apiKey.isEmpty()) {
            connection.setRequestProperty("X-API-Key", apiKey);
        }
        if (body != null) {
            connection.setRequestMethod("POST");
            connection.setDoOutput(true);
            connection.setRequestProperty("Content-Type", "application/json; charset=utf-8");
            byte[] data = body.toString().getBytes(StandardCharsets.UTF_8);
            connection.setFixedLengthStreamingMode(data.length);
            try (OutputStream output = connection.getOutputStream()) {
                output.write(data);
            }
        } else {
            connection.setRequestMethod("GET");
        }
        return connection;
    }

    private static JSONArray toJson(HealthReadResult result) throws Exception {
        JSONArray array = new JSONArray();
        for (HealthMetric metric : result.getMetrics()) {
            JSONObject item = new JSONObject();
            item.put("type", metric.getType());
            item.put("value", metric.getValue());
            item.put("unit", metric.getUnit());
            item.put("measuredAt", metric.getMeasuredAt());
            if (metric.getStartAt() != null) item.put("startAt", metric.getStartAt());
            item.put("sourcePackage", metric.getSourcePackage());
            item.put("sourceRecordId", metric.getSourceRecordId());
            if (metric.getLabel() != null) item.put("label", metric.getLabel());
            array.put(item);
        }
        return array;
    }

    private static String readFully(InputStream stream) throws Exception {
        if (stream == null) return "";
        StringBuilder builder = new StringBuilder();
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(stream, StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) builder.append(line);
        }
        return builder.toString();
    }

    private static String errorMessage(Exception e) {
        String message = e.getMessage();
        if (message == null || message.trim().isEmpty()) message = e.getClass().getSimpleName();
        return message;
    }
}
