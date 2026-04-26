package com.remaslover.authservice.service;

import com.remaslover.authservice.model.dto.response.AuthResponse;
import com.remaslover.authservice.model.entity.RefreshToken;
import reactor.core.publisher.Mono;

import java.util.UUID;

public interface RefreshTokenService {

    Mono<RefreshToken> createRefreshToken(UUID userId);


    Mono<AuthResponse> refreshAccessToken(String refreshTokenValue);


    Mono<Void> revokeAllUserTokens(UUID userId);

}
