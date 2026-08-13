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
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

@Service
@Transactional
@Slf4j
public class AuthService {

    private final UserRepository userRepository;
    private final CandidateRepository candidateRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtTokenProvider tokenProvider;
    private final StringRedisTemplate redisTemplate;

    public AuthService(UserRepository userRepository,
                       CandidateRepository candidateRepository,
                       PasswordEncoder passwordEncoder,
                       JwtTokenProvider tokenProvider,
                       StringRedisTemplate redisTemplate) {
        this.userRepository = userRepository;
        this.candidateRepository = candidateRepository;
        this.passwordEncoder = passwordEncoder;
        this.tokenProvider = tokenProvider;
        this.redisTemplate = redisTemplate;
    }

    public AuthResponse register(RegisterRequest request) {
        if (userRepository.existsByEmail(request.getEmail())) {
            throw new IllegalArgumentException("Email is already in use.");
        }

        // Create core User
        User user = User.builder()
                .email(request.getEmail())
                .passwordHash(passwordEncoder.encode(request.getPassword()))
                .role(request.getRole())
                .build();

        user = userRepository.save(user);

        // If the role is CANDIDATE, create candidate profile
        if (request.getRole() == Role.CANDIDATE) {
            String fullName = request.getFullName();
            if (fullName == null || fullName.trim().isEmpty()) {
                fullName = request.getEmail().split("@")[0]; // Fallback to prefix of email
            }

            Candidate candidate = Candidate.builder()
                    .user(user)
                    .fullName(fullName)
                    .extractedSkills(new ArrayList<>())
                    .build();

            candidateRepository.save(candidate);
            log.info("Created candidate profile for user: {}", user.getEmail());
        }

        // Generate JWT credentials
        String accessToken = tokenProvider.generateAccessToken(user.getEmail(), user.getRole().name());
        String refreshToken = tokenProvider.generateRefreshToken(user.getEmail());

        // Cache Refresh Token in Redis with 7-day expiration (matches token duration)
        storeRefreshToken(user.getEmail(), refreshToken);

        return AuthResponse.builder()
                .accessToken(accessToken)
                .refreshToken(refreshToken)
                .email(user.getEmail())
                .role(user.getRole().name())
                .userId(user.getId())
                .build();
    }

    public AuthResponse login(LoginRequest request) {
        User user = userRepository.findByEmail(request.getEmail())
                .orElseThrow(() -> new BadCredentialsException("Invalid email or password."));

        if (!passwordEncoder.matches(request.getPassword(), user.getPasswordHash())) {
            throw new BadCredentialsException("Invalid email or password.");
        }

        String accessToken = tokenProvider.generateAccessToken(user.getEmail(), user.getRole().name());
        String refreshToken = tokenProvider.generateRefreshToken(user.getEmail());

        // Cache Refresh Token in Redis (overwriting any previous ones)
        storeRefreshToken(user.getEmail(), refreshToken);

        return AuthResponse.builder()
                .accessToken(accessToken)
                .refreshToken(refreshToken)
                .email(user.getEmail())
                .role(user.getRole().name())
                .userId(user.getId())
                .build();
    }

    public AuthResponse refreshToken(String refreshToken) {
        if (!tokenProvider.validateToken(refreshToken)) {
            throw new BadCredentialsException("Invalid or expired refresh token.");
        }

        String email = tokenProvider.getEmailFromToken(refreshToken);
        
        // Validate against Redis cache to ensure the token has not been revoked or replaced
        String cachedToken = redisTemplate.opsForValue().get("refresh_token:" + email);
        if (cachedToken == null || !cachedToken.equals(refreshToken)) {
            throw new BadCredentialsException("Refresh token was revoked or invalidated.");
        }

        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new BadCredentialsException("User not found for refresh token."));

        // Generate new Access and Refresh tokens
        String newAccessToken = tokenProvider.generateAccessToken(user.getEmail(), user.getRole().name());
        String newRefreshToken = tokenProvider.generateRefreshToken(user.getEmail());

        // Update cache
        storeRefreshToken(user.getEmail(), newRefreshToken);

        return AuthResponse.builder()
                .accessToken(newAccessToken)
                .refreshToken(newRefreshToken)
                .email(user.getEmail())
                .role(user.getRole().name())
                .userId(user.getId())
                .build();
    }

    public void logout(String email) {
        redisTemplate.delete("refresh_token:" + email);
        log.info("User logged out, revoked refresh token for email: {}", email);
    }

    private void storeRefreshToken(String email, String token) {
        // Expiration is 7 days, match the JWT refresh token duration
        redisTemplate.opsForValue().set(
                "refresh_token:" + email,
                token,
                7,
                TimeUnit.DAYS
        );
    }
}
