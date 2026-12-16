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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.web.server.ResponseStatusException;

class AuthServiceTest {
    private final UserRepository users = mock(UserRepository.class);
    private final AuthenticationManager authenticationManager = mock(AuthenticationManager.class);
    private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();
    private final JwtService jwtService =
            new JwtService("unit-test-secret-key-that-is-long-enough-2026", 60000);
    private AuthService service;

    @BeforeEach
    void setUp() {
        service = new AuthService(users, encoder, authenticationManager, jwtService);
    }

    // UT-AUTH-01: register stores a BCrypt hash (not the plain password) and returns a token
    @Test
    void registerHashesPasswordAndReturnsToken() {
        AuthResponse response = service.register(
                new RegisterRequest(" tester-a ", "Tester-A@Test.com", "password123"));

        var saved = ArgumentCaptor.forClass(User.class);
        verify(users).save(saved.capture());
        assertThat(saved.getValue().getUsername()).isEqualTo("tester-a");
        assertThat(saved.getValue().getEmail()).isEqualTo("tester-a@test.com");
        assertThat(saved.getValue().getPasswordHash()).startsWith("$2a$").isNotEqualTo("password123");
        assertThat(encoder.matches("password123", saved.getValue().getPasswordHash())).isTrue();
        assertThat(jwtService.getUsername(response.token())).isEqualTo("tester-a");
    }

    // UT-AUTH-02: duplicate username or email is rejected with 409 and nothing is saved
    @Test
    void registerRejectsDuplicateUsernameOrEmail() {
        when(users.existsByUsername("tester-a")).thenReturn(true);
        when(users.existsByEmail("b@test.com")).thenReturn(true);

        assertThatThrownBy(() -> service.register(new RegisterRequest("tester-a", "a@test.com", "password123")))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("already registered");
        assertThatThrownBy(() -> service.register(new RegisterRequest("tester-b", "b@test.com", "password123")))
                .isInstanceOf(ResponseStatusException.class);
        verify(users, never()).save(any());
    }

    // UT-AUTH-03: valid login returns a token for the account
    @Test
    void loginReturnsTokenForAccount() {
        var principal = org.springframework.security.core.userdetails.User
                .withUsername("tester-a").password("x").authorities(List.of()).build();
        when(authenticationManager.authenticate(any()))
                .thenReturn(new UsernamePasswordAuthenticationToken(principal, null, List.of()));
        var user = new User();
        user.setUsername("tester-a");
        user.setEmail("tester-a@test.com");
        when(users.findByUsername("tester-a")).thenReturn(Optional.of(user));

        AuthResponse response = service.login(new LoginRequest("tester-a@test.com", "password123"));

        assertThat(response.username()).isEqualTo("tester-a");
        assertThat(jwtService.getUsername(response.token())).isEqualTo("tester-a");
    }

    // UT-AUTH-04: wrong password is not turned into a token
    @Test
    void loginWithWrongPasswordThrows() {
        when(authenticationManager.authenticate(any())).thenThrow(new BadCredentialsException("Bad credentials"));

        assertThatThrownBy(() -> service.login(new LoginRequest("tester-a", "wrongpass1")))
                .isInstanceOf(BadCredentialsException.class);
    }

    // UT-AUTH-05: a token changed after signing is rejected
    @Test
    void tamperedTokenIsRejected() {
        String token = jwtService.createToken("tester-a");
        String other = new JwtService("a-different-secret-key-that-is-long-enough-2026", 60000)
                .createToken("tester-a");
        String forged = token.substring(0, token.lastIndexOf('.')) + other.substring(other.lastIndexOf('.'));

        assertThatThrownBy(() -> jwtService.getUsername(forged)).isInstanceOf(RuntimeException.class);
    }
}
