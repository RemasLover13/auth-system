package com.remaslover.authservice.service.impl;

import com.remaslover.authservice.handler.exception.InvalidTokenException;
import com.remaslover.authservice.handler.exception.TokenExpiredException;
import com.remaslover.authservice.handler.exception.UserNotFoundException;
import com.remaslover.authservice.model.dto.response.AuthResponse;
import com.remaslover.authservice.model.entity.RefreshToken;
import com.remaslover.authservice.repository.RefreshTokenRepository;
import com.remaslover.authservice.repository.UserRepository;
import com.remaslover.authservice.security.JwtTokenProvider;
import com.remaslover.authservice.service.RefreshTokenService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.reactive.TransactionalOperator;
import reactor.core.publisher.Mono;

import java.time.LocalDateTime;
import java.util.UUID;


@Slf4j
@Service
@RequiredArgsConstructor
public class RefreshTokenServiceImpl implements RefreshTokenService {

    @Value("${jwt.refresh-token-ttl:604800}")
    private long refreshTokenTtl;

    private final RefreshTokenRepository refreshTokenRepository;
    private final UserRepository userRepository;
    private final JwtTokenProvider jwtTokenProvider;
    private final TransactionalOperator transactionalOperator;


    @Override
    public Mono<RefreshToken> createRefreshToken(UUID userId) {

        RefreshToken token = RefreshToken.builder()
                .token(UUID.randomUUID().toString())
                .userId(userId)
                .expiresAt(LocalDateTime.now().plusSeconds(refreshTokenTtl))
                .revoked(false)
                .build();

        return transactionalOperator.transactional(
                refreshTokenRepository.save(token)
                        .doOnSuccess(saved -> log.info("Refresh token created: id={}, userId={}",
                                saved.getId(), saved.getUserId()))
                        .doOnError(error -> log.error("Failed to create refresh token: {}", error.getMessage()))
        );
    }

    @Override
    public Mono<AuthResponse> refreshAccessToken(String refreshTokenValue) {
        return transactionalOperator.transactional(
                refreshTokenRepository.findByToken(refreshTokenValue)
                        .switchIfEmpty(Mono.error(new InvalidTokenException("Invalid refresh token")))
                        .flatMap(oldToken -> {
                            if (!oldToken.isValid()) {
                                return Mono.error(new TokenExpiredException("Refresh token expired or revoked"));
                            }

                            return userRepository.findById(oldToken.getUserId())
                                    .switchIfEmpty(Mono.error(new UserNotFoundException("User not found")))
                                    .flatMap(user -> {
                                        oldToken.setRevoked(true);

                                        RefreshToken newToken = RefreshToken.builder()
                                                .token(UUID.randomUUID().toString())
                                                .userId(user.getId())
                                                .expiresAt(LocalDateTime.now().plusSeconds(refreshTokenTtl))
                                                .revoked(false)
                                                .build();

                                        return refreshTokenRepository.save(oldToken)
                                                .then(refreshTokenRepository.save(newToken))
                                                .thenReturn(newToken);
                                    });
                        })
                        .flatMap(newToken -> userRepository.findById(newToken.getUserId())
                                .map(user -> AuthResponse.builder()
                                        .accessToken(jwtTokenProvider.generateAccessToken(user))
                                        .refreshToken(newToken.getToken())
                                        .expiresIn(3600)
                                        .build()))
                        .doOnSuccess(response -> log.info("Token refreshed successfully"))
                        .doOnError(error -> log.error("Token refresh failed: {}", error.getMessage()))
        );
    }

    @Override
    public Mono<Void> revokeAllUserTokens(UUID userId) {
        return refreshTokenRepository.revokeAllUserTokens(userId)
                .doOnSuccess(count -> log.info("Revoked {} tokens for user: {}", count, userId))
                .then();
    }

}