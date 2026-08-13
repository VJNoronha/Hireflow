package com.hireflow.backend.service;

import com.hireflow.backend.domain.Candidate;
import com.hireflow.backend.domain.Role;
import com.hireflow.backend.domain.User;
import com.hireflow.backend.dto.AuthResponse;
import com.hireflow.backend.dto.LoginRequest;
import com.hireflow.backend.dto.RegisterRequest;
import com.hireflow.backend.repository.CandidateRepository;
import com.hireflow.backend.repository.UserRepository;
import com.hireflow.backend.security.JwtTokenProvider;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private CandidateRepository candidateRepository;

    @Mock
    private PasswordEncoder passwordEncoder;

    @Mock
    private JwtTokenProvider tokenProvider;

    @Mock
    private StringRedisTemplate redisTemplate;

    @Mock
    private ValueOperations<String, String> valueOperations;

    private AuthService authService;

    @BeforeEach
    void setUp() {
        authService = new AuthService(userRepository, candidateRepository, passwordEncoder, tokenProvider, redisTemplate);
    }

    @Test
    void register_Candidate_Success() {
        // Arrange
        RegisterRequest request = new RegisterRequest("candidate@test.com", "password", Role.CANDIDATE, "John Doe");
        User savedUser = User.builder()
                .id(UUID.randomUUID())
                .email(request.getEmail())
                .passwordHash("hashed_password")
                .role(request.getRole())
                .build();

        when(userRepository.existsByEmail(request.getEmail())).thenReturn(false);
        when(passwordEncoder.encode(request.getPassword())).thenReturn("hashed_password");
        when(userRepository.save(any(User.class))).thenReturn(savedUser);
        when(tokenProvider.generateAccessToken(eq(savedUser.getEmail()), anyString())).thenReturn("access_token");
        when(tokenProvider.generateRefreshToken(eq(savedUser.getEmail()))).thenReturn("refresh_token");
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);

        // Act
        AuthResponse response = authService.register(request);

        // Assert
        assertNotNull(response);
        assertEquals("access_token", response.getAccessToken());
        assertEquals("refresh_token", response.getRefreshToken());
        assertEquals(request.getEmail(), response.getEmail());
        assertEquals(Role.CANDIDATE.name(), response.getRole());
        assertEquals(savedUser.getId(), response.getUserId());

        verify(candidateRepository, times(1)).save(any(Candidate.class));
        verify(valueOperations, times(1)).set(eq("refresh_token:" + request.getEmail()), eq("refresh_token"), eq(7L), eq(TimeUnit.DAYS));
    }

    @Test
    void register_DuplicateEmail_ThrowsException() {
        // Arrange
        RegisterRequest request = new RegisterRequest("duplicate@test.com", "password", Role.RECRUITER, null);
        when(userRepository.existsByEmail(request.getEmail())).thenReturn(true);

        // Act & Assert
        assertThrows(IllegalArgumentException.class, () -> authService.register(request));
        verify(userRepository, never()).save(any(User.class));
    }

    @Test
    void login_Success() {
        // Arrange
        LoginRequest request = new LoginRequest("user@test.com", "password");
        User user = User.builder()
                .id(UUID.randomUUID())
                .email(request.getEmail())
                .passwordHash("hashed_password")
                .role(Role.RECRUITER)
                .build();

        when(userRepository.findByEmail(request.getEmail())).thenReturn(Optional.of(user));
        when(passwordEncoder.matches(request.getPassword(), user.getPasswordHash())).thenReturn(true);
        when(tokenProvider.generateAccessToken(eq(user.getEmail()), anyString())).thenReturn("access_token");
        when(tokenProvider.generateRefreshToken(eq(user.getEmail()))).thenReturn("refresh_token");
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);

        // Act
        AuthResponse response = authService.login(request);

        // Assert
        assertNotNull(response);
        assertEquals("access_token", response.getAccessToken());
        assertEquals("refresh_token", response.getRefreshToken());
        verify(valueOperations, times(1)).set(eq("refresh_token:" + request.getEmail()), eq("refresh_token"), eq(7L), eq(TimeUnit.DAYS));
    }

    @Test
    void login_InvalidCredentials_ThrowsException() {
        // Arrange
        LoginRequest request = new LoginRequest("wrong@test.com", "password");
        when(userRepository.findByEmail(request.getEmail())).thenReturn(Optional.empty());

        // Act & Assert
        assertThrows(BadCredentialsException.class, () -> authService.login(request));
    }

    @Test
    void refreshToken_Success() {
        // Arrange
        String oldRefreshToken = "old_refresh_token";
        String email = "user@test.com";
        User user = User.builder()
                .id(UUID.randomUUID())
                .email(email)
                .role(Role.ADMIN)
                .build();

        when(tokenProvider.validateToken(oldRefreshToken)).thenReturn(true);
        when(tokenProvider.getEmailFromToken(oldRefreshToken)).thenReturn(email);
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        when(valueOperations.get("refresh_token:" + email)).thenReturn(oldRefreshToken);
        when(userRepository.findByEmail(email)).thenReturn(Optional.of(user));
        when(tokenProvider.generateAccessToken(eq(email), anyString())).thenReturn("new_access_token");
        when(tokenProvider.generateRefreshToken(eq(email))).thenReturn("new_refresh_token");

        // Act
        AuthResponse response = authService.refreshToken(oldRefreshToken);

        // Assert
        assertNotNull(response);
        assertEquals("new_access_token", response.getAccessToken());
        assertEquals("new_refresh_token", response.getRefreshToken());
        verify(valueOperations, times(1)).set(eq("refresh_token:" + email), eq("new_refresh_token"), eq(7L), eq(TimeUnit.DAYS));
    }

    @Test
    void logout_Success() {
        // Arrange
        String email = "user@test.com";

        // Act
        authService.logout(email);

        // Assert
        verify(redisTemplate, times(1)).delete("refresh_token:" + email);
    }
}
