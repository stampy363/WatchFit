package com.example.watchfit.api;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class WatchFitApiIntegrationTest {
    private static final String TEST_API_KEY = "watchfit-test-api-key-0123456789-abcdef";
    @Autowired private MockMvc mvc;
    @Autowired private ObjectMapper objectMapper;

    @BeforeEach
    void clearDatabase() throws Exception {
        // A unique profile per test avoids test-order dependence.
    }

    @Test
    void healthChecksDatabaseAndReturnsUp() throws Exception {
        mvc.perform(get("/api/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status", is("UP")))
                .andExpect(jsonPath("$.database", is("UP")));
    }

    @Test
    void protectedEndpointsRejectMissingApiKey() throws Exception {
        mvc.perform(get("/api/v1/metrics/summary"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error", is("unauthorized")));
    }

    @Test
    void batchCanBeInsertedReadAndDeduplicated() throws Exception {
        String profile = "integration-" + System.nanoTime();
        String recordId = "record-" + System.nanoTime();
        Map<String, Object> metric = Map.of(
                "type", "steps",
                "value", 1234,
                "unit", "steps",
                "measuredAt", Instant.now().toString(),
                "sourcePackage", "com.huami.watch.hmwatchmanager",
                "sourceRecordId", recordId,
                "label", "Integration test"
        );
        Map<String, Object> payload = Map.of(
                "profileId", profile,
                "deviceName", "WatchFit integration test",
                "sourceSystem", "Health Connect",
                "syncedAt", Instant.now().toString(),
                "metrics", List.of(metric)
        );
        String json = objectMapper.writeValueAsString(payload);

        mvc.perform(post("/api/v1/metrics/batch")
                        .header("X-API-Key", TEST_API_KEY)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.inserted", is(1)))
                .andExpect(jsonPath("$.duplicates", is(0)));

        mvc.perform(get("/api/v1/metrics/summary")
                        .header("X-API-Key", TEST_API_KEY)
                        .param("profileId", profile))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.records", is(1)));

        mvc.perform(get("/api/v1/metrics")
                        .header("X-API-Key", TEST_API_KEY)
                        .param("profileId", profile))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].type", is("steps")))
                .andExpect(jsonPath("$[0].unit", is("steps")));

        mvc.perform(post("/api/v1/metrics/batch")
                        .header("X-API-Key", TEST_API_KEY)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.inserted", is(0)))
                .andExpect(jsonPath("$.updated", is(0)))
                .andExpect(jsonPath("$.duplicates", is(1)));

        Map<String, Object> changedMetric = Map.of(
                "type", "steps",
                "value", 2345,
                "unit", "steps",
                "measuredAt", Instant.now().toString(),
                "sourcePackage", "com.huami.watch.hmwatchmanager",
                "sourceRecordId", recordId,
                "label", "Updated integration test"
        );
        Map<String, Object> changedPayload = Map.of(
                "profileId", profile,
                "deviceName", "WatchFit integration test",
                "sourceSystem", "Health Connect",
                "syncedAt", Instant.now().toString(),
                "metrics", List.of(changedMetric)
        );
        mvc.perform(post("/api/v1/metrics/batch")
                        .header("X-API-Key", TEST_API_KEY)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(changedPayload)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.inserted", is(0)))
                .andExpect(jsonPath("$.updated", is(1)))
                .andExpect(jsonPath("$.duplicates", is(0)));

        mvc.perform(get("/api/v1/metrics")
                        .header("X-API-Key", TEST_API_KEY)
                        .param("profileId", profile))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].value", is(2345.0)));
    }
}
