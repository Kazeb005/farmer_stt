package com.farmtracker.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.farmtracker.model.User;
import com.farmtracker.repository.UserRepository;
import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.security.SignatureException;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;

class JwtSecurityUnitTest {
    private static final String KEY = "unit-test-signing-key-that-is-long-enough-123";
    private final JwtService jwtService = new JwtService(KEY, 60_000);
    private final UserRepository users = mock(UserRepository.class);
    private final UserDetailsService userDetailsService = new SecurityConfig().userDetailsService(users);
    private final JwtAuthenticationFilter filter = new JwtAuthenticationFilter(jwtService, userDetailsService);

    @AfterEach
    void clearContext() {
        SecurityContextHolder.clearContext();
    }

    private void knownUser() {
        var user = new User();
        user.setUsername("tester-a");
        user.setEmail("tester-a@example.com");
        user.setPasswordHash("$2a$10$hash");
        when(users.findByUsernameOrEmail("tester-a", "tester-a")).thenReturn(Optional.of(user));
    }

    private void runFilter(String authorization) throws Exception {
        var request = new MockHttpServletRequest("GET", "/api/fields");
        if (authorization != null) request.addHeader("Authorization", authorization);
        filter.doFilter(request, new MockHttpServletResponse(), new MockFilterChain());
    }

    @Test
    @DisplayName("UT JwtService round-trips the subject")
    void tokenRoundTrip() {
        assertThat(jwtService.getUsername(jwtService.createToken("tester-a"))).isEqualTo("tester-a");
    }

    @Test
    @DisplayName("UT JwtService rejects a token signed with a different key")
    void rejectsForeignSignature() {
        String foreign = new JwtService("another-signing-key-that-is-also-long-enough", 60_000).createToken("x");

        assertThatThrownBy(() -> jwtService.getUsername(foreign)).isInstanceOf(SignatureException.class);
    }

    @Test
    @DisplayName("UT JwtService rejects an expired token")
    void rejectsExpiredToken() {
        String expired = new JwtService(KEY, -1_000).createToken("tester-a");

        assertThatThrownBy(() -> jwtService.getUsername(expired)).isInstanceOf(ExpiredJwtException.class);
    }

    @Test
    @DisplayName("UT filter authenticates a valid bearer token")
    void validBearerAuthenticates() throws Exception {
        knownUser();

        runFilter("Bearer " + jwtService.createToken("tester-a"));

        var auth = SecurityContextHolder.getContext().getAuthentication();
        assertThat(auth).isNotNull();
        assertThat(auth.getName()).isEqualTo("tester-a");
    }

    @Test
    @DisplayName("UT filter leaves the request anonymous without an Authorization header")
    void missingHeader() throws Exception {
        runFilter(null);

        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
    }

    @Test
    @DisplayName("UT filter ignores non-Bearer schemes")
    void nonBearerScheme() throws Exception {
        runFilter("Basic dGVzdGVyLWE6UGFzc3dvcmQxMjM=");

        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
    }

    @Test
    @DisplayName("UT filter clears the context for an invalid token")
    void invalidTokenClearsContext() throws Exception {
        runFilter("Bearer not-a-jwt");

        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
    }

    @Test
    @DisplayName("UT filter clears the context when the token's account no longer exists")
    void tokenForMissingUser() throws Exception {
        when(users.findByUsernameOrEmail("ghost", "ghost")).thenReturn(Optional.empty());

        runFilter("Bearer " + jwtService.createToken("ghost"));

        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
    }

    @Test
    @DisplayName("UT filter does not replace an existing authentication")
    void existingAuthenticationIsKept() throws Exception {
        var existing = new UsernamePasswordAuthenticationToken("already", null, List.of());
        SecurityContextHolder.getContext().setAuthentication(existing);

        runFilter("Bearer " + jwtService.createToken("tester-a"));

        assertThat(SecurityContextHolder.getContext().getAuthentication()).isSameAs(existing);
        verify(users, never()).findByUsernameOrEmail("tester-a", "tester-a");
    }

    @Test
    @DisplayName("UT userDetailsService resolves by username or email and rejects unknown identifiers")
    void userDetailsLookup() {
        knownUser();

        assertThat(userDetailsService.loadUserByUsername("tester-a").getUsername()).isEqualTo("tester-a");
        assertThatThrownBy(() -> userDetailsService.loadUserByUsername("nobody"))
                .isInstanceOf(UsernameNotFoundException.class);
    }
}
