
package com.example.watchfit.api;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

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

    private static final String TEST_API_KEY =
            "watchfit-test-api-key-0123456789-abcdef";

    private static final String TEST_PASSWORD =
            "WatchFitIntegration2026!";

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper objectMapper;

    record TestUser(String token, String profileId) {}

    private TestUser registerUser(String label) throws Exception {

        String email = "integration-" + label + "-"
                + System.nanoTime() + "@example.com";

        Map<String, Object> registration = Map.of(
                "displayName", "Integration " + label,
                "email", email,
                "password", TEST_PASSWORD
        );

        MvcResult result = mvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(registration)))
             .andExpect(status().isCreated())
.andExpect(jsonPath("$.accessToken").isNotEmpty())
.andExpect(jsonPath("$.profileId").isNotEmpty())
                .andReturn();

        JsonNode response = objectMapper.readTree(
                result.getResponse().getContentAsString()
        );

        return new TestUser(
                response.get("accessToken").asText(),
                response.get("profileId").asText()
        );
    }

    private Map<String, Object> createMetric(
            String recordId,
            int value,
            String label
    ) {
        return Map.of(
                "type", "steps",
                "value", value,
                "unit", "steps",
                "measuredAt", Instant.now().toString(),
                "sourcePackage", "com.huami.watch.hmwatchmanager",
                "sourceRecordId", recordId,
                "label", label
        );
    }

    private String createPayload(
            String profileId,
            String recordId,
            int value,
            String label
    ) throws Exception {

        Map<String, Object> payload = Map.of(
                "profileId", profileId,
                "deviceName", "WatchFit integration test",
                "sourceSystem", "Health Connect",
                "syncedAt", Instant.now().toString(),
                "metrics", List.of(
                        createMetric(recordId, value, label)
                )
        );

        return objectMapper.writeValueAsString(payload);
    }

    private org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder
    authenticatedPost(String path, TestUser user, String json) {

        return post(path)
                .header("X-API-Key", TEST_API_KEY)
                .header("Authorization", "Bearer " + user.token())
                .contentType(MediaType.APPLICATION_JSON)
                .content(json);
    }

    private org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder
    authenticatedGet(String path, TestUser user) {

        return get(path)
                .header("X-API-Key", TEST_API_KEY)
                .header("Authorization", "Bearer " + user.token());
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

        TestUser user = registerUser("missing-key");

        mvc.perform(get("/api/v1/metrics/summary")
                        .header("Authorization", "Bearer " + user.token()))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void protectedEndpointsRejectMissingJwt() throws Exception {

        mvc.perform(get("/api/v1/metrics/summary")
                        .header("X-API-Key", TEST_API_KEY))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void batchCanBeInsertedReadAndDeduplicated() throws Exception {

        TestUser user = registerUser("metrics");

        String recordId = "record-" + System.nanoTime();

        // Deliberately send a forged profileId.
        // The server must use the profileId from JWT instead.
        String forgedProfileId = "forged-" + System.nanoTime();

        String json = createPayload(
                forgedProfileId,
                recordId,
                1234,
                "Integration test"
        );

        mvc.perform(authenticatedPost(
                        "/api/v1/metrics/batch", user, json))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.inserted", is(1)))
                .andExpect(jsonPath("$.duplicates", is(0)))
                .andExpect(jsonPath("$.profileId", is(user.profileId())));

        mvc.perform(authenticatedGet(
                        "/api/v1/metrics/summary", user))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.records", is(1)));

        mvc.perform(authenticatedGet(
                        "/api/v1/metrics", user))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].type", is("steps")))
                .andExpect(jsonPath("$[0].unit", is("steps")));

        // Repeating the same record must not create a duplicate.
        mvc.perform(authenticatedPost(
                        "/api/v1/metrics/batch", user, json))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.inserted", is(0)))
                .andExpect(jsonPath("$.updated", is(0)))
                .andExpect(jsonPath("$.duplicates", is(1)));

        // Updating the same source record must update the existing metric.
        String changedJson = createPayload(
                forgedProfileId,
                recordId,
                2345,
                "Updated integration test"
        );

        mvc.perform(authenticatedPost(
                        "/api/v1/metrics/batch", user, changedJson))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.inserted", is(0)))
                .andExpect(jsonPath("$.updated", is(1)))
                .andExpect(jsonPath("$.duplicates", is(0)));

        mvc.perform(authenticatedGet(
                        "/api/v1/metrics", user))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].value", is(2345.0)));
    }

    @Test
    void usersCannotReadEachOthersMetrics() throws Exception {

        TestUser userA = registerUser("isolation-a");
        TestUser userB = registerUser("isolation-b");

        String recordId = "private-record-" + System.nanoTime();

        String payload = createPayload(
                userB.profileId(),
                recordId,
                5678,
                "Private metric belonging to user A"
        );

        // User A sends a forged profileId belonging to user B.
        mvc.perform(authenticatedPost(
                        "/api/v1/metrics/batch", userA, payload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.profileId", is(userA.profileId())));

        // User A can see their own metric.
        mvc.perform(authenticatedGet(
                        "/api/v1/metrics", userA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)));

        // User B must not see User A's metric.
        mvc.perform(authenticatedGet(
                        "/api/v1/metrics", userB))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(0)));

        mvc.perform(authenticatedGet(
                        "/api/v1/metrics/summary", userB))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.records", is(0)));
    }
}
