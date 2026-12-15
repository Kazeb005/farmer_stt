package com.farmtracker.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.farmtracker.dto.AuthDtos.AuthResponse;
import com.farmtracker.dto.AuthDtos.LoginRequest;
import com.farmtracker.dto.AuthDtos.RegisterRequest;
import com.farmtracker.model.User;
import com.farmtracker.repository.UserRepository;
import com.farmtracker.security.JwtService;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.web.server.ResponseStatusException;

class AuthServiceTest {
    private final UserRepository users = mock(UserRepository.class);
    private final AuthenticationManager authenticationManager = mock(AuthenticationManager.class);
    private final JwtService jwtService = new JwtService("unit-test-signing-key-that-is-long-enough-123", 60_000);
    private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();
    private final AuthService service = new AuthService(users, encoder, authenticationManager, jwtService);

    @Test
    @DisplayName("UT register trims username, lowercases email, hashes the password, and issues a token")
    void registerNormalisesAndHashes() {
        AuthResponse response = service.register(new RegisterRequest(" tester-a ", " Tester-A@Example.COM ",
                "Password123"));

        var saved = ArgumentCaptor.forClass(User.class);
        verify(users).save(saved.capture());
        assertThat(saved.getValue().getUsername()).isEqualTo("tester-a");
        assertThat(saved.getValue().getEmail()).isEqualTo("tester-a@example.com");
        assertThat(saved.getValue().getPasswordHash()).isNotEqualTo("Password123");
        assertThat(encoder.matches("Password123", saved.getValue().getPasswordHash())).isTrue();
        assertThat(jwtService.getUsername(response.token())).isEqualTo("tester-a");
    }

    @Test
    @DisplayName("UT register with a taken username returns 409 and saves nothing")
    void duplicateUsername() {
        when(users.existsByUsername("tester-a")).thenReturn(true);

        assertThatThrownBy(() -> service.register(new RegisterRequest("tester-a", "new@example.com", "Password123")))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.CONFLICT));
        verify(users, never()).save(any());
    }

    @Test
    @DisplayName("UT register with a taken email (any case) returns 409 and saves nothing")
    void duplicateEmail() {
        when(users.existsByEmail("tester-a@example.com")).thenReturn(true);

        assertThatThrownBy(() -> service.register(new RegisterRequest("new", "TESTER-A@example.com", "Password123")))
                .isInstanceOf(ResponseStatusException.class);
        verify(users, never()).save(any());
    }

    @Test
    @DisplayName("UT login returns the canonical username, email, and a valid token")
    void loginReturnsAccount() {
        var user = new User();
        user.setUsername("tester-a");
        user.setEmail("tester-a@example.com");
        var principal = org.springframework.security.core.userdetails.User.withUsername("tester-a")
                .password("x").authorities(List.of()).build();
        when(authenticationManager.authenticate(any()))
                .thenReturn(new UsernamePasswordAuthenticationToken(principal, null, List.of()));
        when(users.findByUsername("tester-a")).thenReturn(Optional.of(user));

        AuthResponse response = service.login(new LoginRequest("tester-a@example.com", "Password123"));

        assertThat(response.username()).isEqualTo("tester-a");
        assertThat(response.email()).isEqualTo("tester-a@example.com");
        assertThat(jwtService.getUsername(response.token())).isEqualTo("tester-a");
    }

    @Test
    @DisplayName("UT login propagates bad credentials and issues no token")
    void loginWithBadCredentials() {
        when(authenticationManager.authenticate(any())).thenThrow(new BadCredentialsException("Bad credentials"));

        assertThatThrownBy(() -> service.login(new LoginRequest("tester-a", "wrong")))
                .isInstanceOf(BadCredentialsException.class);
    }
}
