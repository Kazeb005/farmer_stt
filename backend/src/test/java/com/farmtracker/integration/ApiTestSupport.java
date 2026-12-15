package com.farmtracker.integration;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.farmtracker.repository.CropRepository;
import com.farmtracker.repository.ExpenseRepository;
import com.farmtracker.repository.FarmFieldRepository;
import com.farmtracker.repository.HarvestRepository;
import com.farmtracker.repository.LivestockRepository;
import com.farmtracker.repository.UserRepository;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.ActiveProfiles;

/**
 * Starts the real application on a random port against the isolated farm_tracker_test
 * PostgreSQL database and sends genuine HTTP requests, so Spring Security, validation,
 * error rendering, and JPA persistence are all exercised together.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
abstract class ApiTestSupport {
    static final String PASSWORD = "Password123";

    @LocalServerPort
    int port;

    @Autowired UserRepository users;
    @Autowired FarmFieldRepository fields;
    @Autowired CropRepository crops;
    @Autowired HarvestRepository harvests;
    @Autowired ExpenseRepository expenses;
    @Autowired LivestockRepository livestock;

    final ObjectMapper mapper = new ObjectMapper();
    private final HttpClient http = HttpClient.newHttpClient();

    @BeforeEach
    void resetDatabase() {
        harvests.deleteAll();
        expenses.deleteAll();
        crops.deleteAll();
        livestock.deleteAll();
        fields.deleteAll();
        users.deleteAll();
    }

    record Response(int status, String body, java.net.http.HttpHeaders headers) {
        JsonNode json() {
            try {
                return body.isBlank() ? null : new ObjectMapper().readTree(body);
            } catch (IOException e) {
                throw new IllegalStateException("Response is not JSON: " + body, e);
            }
        }
    }

    Response send(String method, String path, Object body, String token, Map<String, String> headers) {
        try {
            var builder = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path));
            String payload = body == null ? null
                    : body instanceof String raw ? raw : mapper.writeValueAsString(body);
            builder.method(method, payload == null ? HttpRequest.BodyPublishers.noBody()
                    : HttpRequest.BodyPublishers.ofString(payload));
            if (payload != null) builder.header("Content-Type", "application/json");
            if (token != null) builder.header("Authorization", "Bearer " + token);
            headers.forEach(builder::header);
            HttpResponse<String> response = http.send(builder.build(), HttpResponse.BodyHandlers.ofString());
            return new Response(response.statusCode(), response.body(), response.headers());
        } catch (IOException | InterruptedException e) {
            throw new IllegalStateException(e);
        }
    }

    Response get(String path, String token) {
        return send("GET", path, null, token, Map.of());
    }

    Response post(String path, Object body, String token) {
        return send("POST", path, body, token, Map.of());
    }

    Response put(String path, Object body, String token) {
        return send("PUT", path, body, token, Map.of());
    }

    Response delete(String path, String token) {
        return send("DELETE", path, null, token, Map.of());
    }

    Response register(String username, String email, String password) {
        return post("/api/auth/register",
                Map.of("username", username, "email", email, "password", password), null);
    }

    String registerAndGetToken(String username) {
        Response response = register(username, username + "@example.com", PASSWORD);
        assertThat(response.status()).as(response.body()).isEqualTo(200);
        return response.json().get("token").asText();
    }

    long createField(String token, String name, String size) {
        Response response = post("/api/fields", Map.of("name", name, "location", "North",
                "sizeHectares", size, "soilType", "Loam"), token);
        assertThat(response.status()).as(response.body()).isEqualTo(200);
        return response.json().get("id").asLong();
    }

    long createCrop(String token, long fieldId, String name, String planted, String expected) {
        var body = new java.util.HashMap<String, Object>();
        body.put("name", name);
        body.put("type", "Hybrid");
        body.put("plantingDate", planted);
        body.put("expectedHarvestDate", expected);
        body.put("status", "PLANTED");
        Response response = post("/api/fields/" + fieldId + "/crops", body, token);
        assertThat(response.status()).as(response.body()).isEqualTo(200);
        return response.json().get("id").asLong();
    }

    long addExpense(String token, long cropId, String category, String amount) {
        Response response = post("/api/crops/" + cropId + "/expenses", Map.of("category", category,
                "amount", amount, "expenseDate", "2026-04-01"), token);
        assertThat(response.status()).as(response.body()).isEqualTo(200);
        return response.json().get("id").asLong();
    }

    /** Error bodies must never leak internals such as stack traces, SQL, or credentials. */
    static void assertNoInternalDetails(Response response) {
        assertThat(response.body())
                .doesNotContain("trace")
                .doesNotContain("Exception")
                .doesNotContain("at com.")
                .doesNotContainIgnoringCase("select ")
                .doesNotContainIgnoringCase("insert into")
                .doesNotContain("password_hash")
                .doesNotContain("$2a$");
    }
}
