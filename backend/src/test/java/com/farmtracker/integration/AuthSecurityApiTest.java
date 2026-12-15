package com.farmtracker.integration;

import static org.assertj.core.api.Assertions.assertThat;

import com.farmtracker.model.User;
import com.farmtracker.security.JwtService;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.password.PasswordEncoder;

class AuthSecurityApiTest extends ApiTestSupport {
    @Autowired PasswordEncoder passwordEncoder;

    @Test
    @DisplayName("TC-AUTH-001 registration creates the account, returns a JWT, and stores a BCrypt hash")
    void registrationCreatesAccountWithHashedPassword() {
        Response response = register("tester-a", "Tester-A@Example.com", PASSWORD);

        assertThat(response.status()).isEqualTo(200);
        assertThat(response.json().get("token").asText()).isNotBlank();
        assertThat(response.json().get("username").asText()).isEqualTo("tester-a");
        assertThat(response.json().get("email").asText()).isEqualTo("tester-a@example.com");
        assertThat(response.body()).doesNotContain(PASSWORD).doesNotContain("password");
        User stored = users.findByUsername("tester-a").orElseThrow();
        assertThat(stored.getPasswordHash()).isNotEqualTo(PASSWORD).startsWith("$2a$");
        assertThat(passwordEncoder.matches(PASSWORD, stored.getPasswordHash())).isTrue();
    }

    @ParameterizedTest(name = "TC-AUTH-002 duplicate {0} is rejected")
    @CsvSource({
            "username, tester-a, other@example.com",
            "email, someone-else, tester-a@example.com",
            "email (different case), someone-else, TESTER-A@EXAMPLE.COM"})
    void duplicateRegistrationIsRejected(String label, String username, String email) {
        registerAndGetToken("tester-a");

        Response response = register(username, email, PASSWORD);

        assertThat(response.status()).isEqualTo(409);
        assertThat(response.body()).contains("already registered");
        assertThat(users.count()).isEqualTo(1);
    }

    @ParameterizedTest(name = "TC-AUTH-003 invalid registration [{0}] is rejected")
    @CsvSource(delimiter = '|', value = {
            "invalid email      | invalid-user | not-an-email      | Password123 | email",
            "7-char password    | invalid-user | inv@example.com   | Pass123     | password",
            "blank username     | ' '          | inv@example.com   | Password123 | username",
            "41-char username   | aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa | inv@example.com | Password123 | username"})
    void invalidRegistrationIsRejected(String label, String username, String email, String password,
                                       String offendingField) {
        Response response = register(username, email, password);

        assertThat(response.status()).isEqualTo(400);
        assertThat(users.count()).isZero();
        assertThat(response.body()).as("validation message names the field").contains(offendingField);
        assertNoInternalDetails(response);
    }

    @Test
    @DisplayName("TC-AUTH-003 boundary: password of exactly 8 characters is accepted")
    void eightCharacterPasswordIsAccepted() {
        assertThat(register("boundary", "boundary@example.com", "Pass1234").status()).isEqualTo(200);
    }

    @Test
    @DisplayName("TC-AUTH-004 login with username and correct password returns a usable JWT")
    void loginWithUsername() {
        registerAndGetToken("tester-a");

        Response response = post("/api/auth/login",
                Map.of("identifier", "tester-a", "password", PASSWORD), null);

        assertThat(response.status()).isEqualTo(200);
        assertThat(response.json().get("username").asText()).isEqualTo("tester-a");
        assertThat(response.json().get("email").asText()).isEqualTo("tester-a@example.com");
        assertThat(get("/api/fields", response.json().get("token").asText()).status()).isEqualTo(200);
    }

    @Test
    @DisplayName("TC-AUTH-005 login with email and correct password returns a usable JWT")
    void loginWithEmail() {
        registerAndGetToken("tester-a");

        Response response = post("/api/auth/login",
                Map.of("identifier", "tester-a@example.com", "password", PASSWORD), null);

        assertThat(response.status()).isEqualTo(200);
        assertThat(response.json().get("username").asText()).isEqualTo("tester-a");
        assertThat(get("/api/dashboard", response.json().get("token").asText()).status()).isEqualTo(200);
    }

    @Test
    @DisplayName("TC-AUTH-005 error guessing: login with email typed in a different case")
    void loginWithEmailInDifferentCase() {
        registerAndGetToken("tester-a");

        Response response = post("/api/auth/login",
                Map.of("identifier", "Tester-A@Example.COM", "password", PASSWORD), null);

        assertThat(response.status()).isEqualTo(200);
    }

    @ParameterizedTest(name = "TC-AUTH-006 login with {0} fails")
    @CsvSource({"wrong password, tester-a, WrongPass999", "unknown identifier, nobody, Password123"})
    void badCredentialsAreRejected(String label, String identifier, String password) {
        registerAndGetToken("tester-a");

        Response response = post("/api/auth/login",
                Map.of("identifier", identifier, "password", password), null);

        assertThat(response.status()).isIn(401, 404);
        assertThat(response.body()).doesNotContain("token").contains("Invalid username, email, or password");
        assertNoInternalDetails(response);
    }

    @Test
    @DisplayName("TC-AUTH-007 after sign-out (token discarded) protected data returns 401")
    void protectedDataUnavailableAfterSignOut() {
        String token = registerAndGetToken("tester-a");
        assertThat(get("/api/fields", token).status()).isEqualTo(200);

        // The frontend signs out by deleting the stored token, so the next request carries none.
        Response response = get("/api/fields", null);

        assertThat(response.status()).isEqualTo(401);
    }

    @ParameterizedTest(name = "TC-AUTH-008 {0} {1} without a bearer token is rejected")
    @CsvSource({"GET, /api/fields", "GET, /api/crops", "GET, /api/livestock", "GET, /api/dashboard",
            "POST, /api/fields", "PUT, /api/fields/1", "DELETE, /api/crops/1",
            "GET, /api/crops/1/expenses", "POST, /api/crops/1/harvest"})
    void protectedEndpointsRequireToken(String method, String path) {
        Response response = send(method, path, method.equals("GET") || method.equals("DELETE") ? null : "{}",
                null, Map.of());

        assertThat(response.status()).isEqualTo(401);
        assertThat(response.body()).doesNotContain("\"id\"");
    }

    @ParameterizedTest(name = "SEC invalid JWT [{0}] does not grant access")
    @CsvSource({"garbage, not-a-jwt",
            "wrong signature, eyJhbGciOiJIUzI1NiJ9.eyJzdWIiOiJ0ZXN0ZXItYSJ9.c2lnbmF0dXJlLWZvcmdlZA"})
    void invalidJwtIsRejected(String label, String token) {
        registerAndGetToken("tester-a");

        assertThat(get("/api/fields", token).status()).isEqualTo(401);
    }

    @Test
    @DisplayName("SEC expired JWT does not grant access")
    void expiredJwtIsRejected() {
        registerAndGetToken("tester-a");
        String expired = new JwtService("test-only-signing-key-for-farm-tracker-integration-tests", -1000)
                .createToken("tester-a");

        assertThat(get("/api/fields", expired).status()).isEqualTo(401);
    }

    @Test
    @DisplayName("SEC token for an account that no longer exists does not grant access")
    void tokenForDeletedAccountIsRejected() {
        String token = registerAndGetToken("tester-a");
        users.deleteAll();

        assertThat(get("/api/fields", token).status()).isEqualTo(401);
    }

    @Test
    @DisplayName("SEC CORS allows the configured frontend origin")
    void corsAllowsConfiguredOrigin() {
        Response response = send("OPTIONS", "/api/auth/login", null, null, Map.of(
                "Origin", "http://localhost:5173", "Access-Control-Request-Method", "POST",
                "Access-Control-Request-Headers", "content-type"));

        assertThat(response.status()).isEqualTo(200);
        assertThat(response.headers().firstValue("Access-Control-Allow-Origin"))
                .contains("http://localhost:5173");
    }

    @Test
    @DisplayName("SEC CORS rejects an unknown origin")
    void corsRejectsOtherOrigin() {
        Response response = send("OPTIONS", "/api/auth/login", null, null, Map.of(
                "Origin", "http://evil.example", "Access-Control-Request-Method", "POST"));

        assertThat(response.status()).isEqualTo(403);
        assertThat(response.headers().firstValue("Access-Control-Allow-Origin")).isEmpty();
    }

    @Test
    @DisplayName("SEC malformed JSON is rejected with 400 and no internal details")
    void malformedJsonIsRejectedCleanly() {
        Response response = post("/api/auth/register", "{\"username\": ", null);

        assertThat(response.status()).isEqualTo(400);
        assertNoInternalDetails(response);
    }
}
