package com.remaslover.authservice.module.service;

import com.remaslover.authservice.handler.exception.InvalidTokenException;
import com.remaslover.authservice.handler.exception.TokenExpiredException;
import com.remaslover.authservice.model.entity.User;
import com.remaslover.authservice.security.JwtTokenProvider;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.MalformedJwtException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;
import reactor.test.StepVerifier;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.UUID;

import static org.assertj.core.api.Assertions.within;
import static org.assertj.core.api.AssertionsForClassTypes.assertThat;


@ExtendWith(MockitoExtension.class)
class JwtTokenProviderTest {

    private JwtTokenProvider jwtTokenProvider;

    private static final String TEST_SECRET =
            "2e38b90ff061faa9522fa42be5919268b6ab87a5c2f2eeae9ecd0ae4b51d74e4";

    private User testUser;

    @BeforeEach
    void setUp() {
        jwtTokenProvider = new JwtTokenProvider();
        ReflectionTestUtils.setField(jwtTokenProvider, "secret", TEST_SECRET);
        ReflectionTestUtils.setField(jwtTokenProvider, "accessTokenTtl", 3600L);
        ReflectionTestUtils.setField(jwtTokenProvider, "refreshTokenTtl", 604800L);

        testUser = User.builder()
                .id(UUID.randomUUID())
                .email("test@example.com")
                .verified(true)
                .build();
    }


    @Test
    void generateAccessToken_ShouldCreateValidToken() {
        String token = jwtTokenProvider.generateAccessToken(testUser);

        assertThat(token).isNotBlank();

        String[] parts = token.split("\\.");
        assertThat(parts).hasSize(3);

        byte[] payloadBytes = Base64.getUrlDecoder().decode(parts[1]);
        String payloadJson = new String(payloadBytes, StandardCharsets.UTF_8);

        assertThat(payloadJson)
                .contains("\"sub\":\"" + testUser.getId() + "\"")
                .contains("\"email\":\"test@example.com\"")
                .contains("\"verified\":true");
    }

    @Test
    void generateAccessToken_ShouldIncludeExpiration() {
        String token = jwtTokenProvider.generateAccessToken(testUser);

        Claims claims = jwtTokenProvider.validateToken(token).block();

        assertThat(claims).isNotNull();
        Instant expiration = claims.getExpiration().toInstant();
        Instant expectedExpiry = Instant.now().plusSeconds(3600);

        assertThat(expiration).isCloseTo(expectedExpiry, within(5, ChronoUnit.SECONDS));
    }


    @Test
    void validateToken_ValidToken_ShouldReturnClaims() {
        String token = jwtTokenProvider.generateAccessToken(testUser);

        StepVerifier.create(jwtTokenProvider.validateToken(token))
                .assertNext(claims -> {
                    assertThat(claims.getSubject())
                            .isEqualTo(testUser.getId().toString());
                    assertThat(claims.get("email", String.class))
                            .isEqualTo("test@example.com");
                    assertThat(claims.get("verified", Boolean.class)).isTrue();
                })
                .verifyComplete();
    }

    @Test
    void validateToken_ExpiredToken_ShouldThrowTokenExpiredException() {
        ReflectionTestUtils.setField(jwtTokenProvider, "accessTokenTtl", -1L);
        String expiredToken = jwtTokenProvider.generateAccessToken(testUser);

        ReflectionTestUtils.setField(jwtTokenProvider, "accessTokenTtl", 3600L);

        StepVerifier.create(jwtTokenProvider.validateToken(expiredToken))
                .expectError(TokenExpiredException.class)
                .verify();
    }

    @Test
    void validateToken_TamperedToken_ShouldThrowInvalidTokenException() {
        String validToken = jwtTokenProvider.generateAccessToken(testUser);
        String tamperedToken = validToken.substring(0, validToken.length() - 4) + "XXXX";

        StepVerifier.create(jwtTokenProvider.validateToken(tamperedToken))
                .expectErrorMatches(throwable ->
                        throwable instanceof InvalidTokenException &&
                                throwable.getMessage().contains("Invalid token signature"))
                .verify();
    }

    @Test
    void validateToken_MalformedToken_ShouldThrowMalformedJwtException() {
        String malformedToken = "this.is.not.a.valid.jwt";

        StepVerifier.create(jwtTokenProvider.validateToken(malformedToken))
                .expectError(MalformedJwtException.class)
                .verify();
    }

    @Test
    void validateToken_TokenSignedWithDifferentKey_ShouldThrowInvalidTokenException() {
        JwtTokenProvider otherProvider = new JwtTokenProvider();
        ReflectionTestUtils.setField(otherProvider, "secret",
                "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa");
        ReflectionTestUtils.setField(otherProvider, "accessTokenTtl", 3600L);
        String foreignToken = otherProvider.generateAccessToken(testUser);

        StepVerifier.create(jwtTokenProvider.validateToken(foreignToken))
                .expectError(InvalidTokenException.class)
                .verify();
    }


    @Test
    void getUserIdFromToken_ValidToken_ShouldReturnUserId() {
        String token = jwtTokenProvider.generateAccessToken(testUser);

        StepVerifier.create(jwtTokenProvider.getUserIdFromToken(token))
                .assertNext(userId -> assertThat(userId).isEqualTo(testUser.getId()))
                .verifyComplete();
    }

    @Test
    void getUserIdFromToken_ExpiredToken_ShouldThrowTokenExpiredException() {
        ReflectionTestUtils.setField(jwtTokenProvider, "accessTokenTtl", -1L);
        String expiredToken = jwtTokenProvider.generateAccessToken(testUser);
        ReflectionTestUtils.setField(jwtTokenProvider, "accessTokenTtl", 3600L);

        StepVerifier.create(jwtTokenProvider.getUserIdFromToken(expiredToken))
                .expectError(TokenExpiredException.class)
                .verify();
    }
}