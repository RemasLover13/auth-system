package com.remaslover.authservice.module.service;

import com.remaslover.authservice.handler.exception.InvalidTokenException;
import com.remaslover.authservice.handler.exception.TokenExpiredException;
import com.remaslover.authservice.handler.exception.UserNotFoundException;
import com.remaslover.authservice.model.entity.RefreshToken;
import com.remaslover.authservice.repository.RefreshTokenRepository;
import com.remaslover.authservice.repository.UserRepository;
import com.remaslover.authservice.service.impl.RefreshTokenServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.reactive.TransactionalOperator;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import static org.assertj.core.api.Assertions.within;
import static org.assertj.core.api.AssertionsForClassTypes.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;


@ExtendWith(MockitoExtension.class)
class RefreshTokenServiceImplTest {

    @Mock
    private RefreshTokenRepository refreshTokenRepository;

    @Mock
    private UserRepository userRepository;


    @Mock
    private TransactionalOperator transactionalOperator;

    @InjectMocks
    private RefreshTokenServiceImpl refreshTokenService;

    private static final long REFRESH_TOKEN_TTL = 604800L;

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(refreshTokenService, "refreshTokenTtl", REFRESH_TOKEN_TTL);

        lenient().when(transactionalOperator.transactional(any(Mono.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
    }


    @Test
    void createRefreshToken_ShouldSaveAndReturnToken() {
        UUID userId = UUID.randomUUID();

        when(refreshTokenRepository.save(any(RefreshToken.class)))
                .thenAnswer(invocation -> {
                    RefreshToken token = invocation.getArgument(0);
                    token.setId(UUID.randomUUID());
                    return Mono.just(token);
                });

        StepVerifier.create(refreshTokenService.createRefreshToken(userId))
                .assertNext(token -> {
                    assertThat(token.getId()).isNotNull();
                    assertThat(token.getUserId()).isEqualTo(userId);
                    assertThat(token.getToken()).isNotBlank();
                    assertThat(token.isRevoked()).isFalse();
                    assertThat(token.getExpiresAt())
                            .isCloseTo(LocalDateTime.now().plusSeconds(REFRESH_TOKEN_TTL),
                                    within(5, ChronoUnit.SECONDS));
                })
                .verifyComplete();

        verify(refreshTokenRepository).save(argThat(t ->
                t.getUserId().equals(userId) && !t.isRevoked()));
    }


    @Test
    void refreshAccessToken_UnknownToken_ShouldThrowInvalidTokenException() {
        String unknownToken = "unknown-token";
        when(refreshTokenRepository.findByToken(unknownToken))
                .thenReturn(Mono.empty());

        StepVerifier.create(refreshTokenService.refreshAccessToken(unknownToken))
                .expectErrorMatches(throwable ->
                        throwable instanceof InvalidTokenException &&
                                throwable.getMessage().contains("Invalid refresh token"))
                .verify();

        verify(refreshTokenRepository, never()).save(any());
    }

    @Test
    void refreshAccessToken_ExpiredToken_ShouldThrowTokenExpiredException() {
        String expiredTokenValue = "expired-token";
        RefreshToken expiredToken = RefreshToken.builder()
                .id(UUID.randomUUID())
                .token(expiredTokenValue)
                .userId(UUID.randomUUID())
                .expiresAt(LocalDateTime.now().minusDays(1))
                .revoked(false)
                .build();

        when(refreshTokenRepository.findByToken(expiredTokenValue))
                .thenReturn(Mono.just(expiredToken));

        StepVerifier.create(refreshTokenService.refreshAccessToken(expiredTokenValue))
                .expectError(TokenExpiredException.class)
                .verify();

        verify(refreshTokenRepository, never()).save(any());
    }

    @Test
    void refreshAccessToken_RevokedToken_ShouldThrowTokenExpiredException() {
        String revokedTokenValue = "revoked-token";
        RefreshToken revokedToken = RefreshToken.builder()
                .id(UUID.randomUUID())
                .token(revokedTokenValue)
                .userId(UUID.randomUUID())
                .expiresAt(LocalDateTime.now().plusDays(1))
                .revoked(true)
                .build();

        when(refreshTokenRepository.findByToken(revokedTokenValue))
                .thenReturn(Mono.just(revokedToken));

        StepVerifier.create(refreshTokenService.refreshAccessToken(revokedTokenValue))
                .expectError(TokenExpiredException.class)
                .verify();

        verify(refreshTokenRepository, never()).save(any());
    }

    @Test
    void refreshAccessToken_TokenValidButUserNotFound_ShouldThrowUserNotFoundException() {
        String tokenValue = "valid-token";
        UUID userId = UUID.randomUUID();
        RefreshToken token = RefreshToken.builder()
                .id(UUID.randomUUID())
                .token(tokenValue)
                .userId(userId)
                .expiresAt(LocalDateTime.now().plusDays(1))
                .revoked(false)
                .build();

        when(refreshTokenRepository.findByToken(tokenValue))
                .thenReturn(Mono.just(token));
        when(userRepository.findById(userId))
                .thenReturn(Mono.empty());

        StepVerifier.create(refreshTokenService.refreshAccessToken(tokenValue))
                .expectError(UserNotFoundException.class)
                .verify();
    }


    @Test
    void revokeAllUserTokens_ShouldCallRepositoryAndComplete() {
        UUID userId = UUID.randomUUID();
        when(refreshTokenRepository.revokeAllUserTokens(userId))
                .thenReturn(Mono.just(3));

        StepVerifier.create(refreshTokenService.revokeAllUserTokens(userId))
                .verifyComplete();

        verify(refreshTokenRepository).revokeAllUserTokens(userId);
    }

}