package com.remaslover.authservice.it.service;

import com.remaslover.authservice.handler.exception.InvalidTokenException;
import com.remaslover.authservice.it.config.AbstractIntegrationTest;
import com.remaslover.authservice.model.entity.RefreshToken;
import com.remaslover.authservice.model.entity.User;
import com.remaslover.authservice.repository.RefreshTokenRepository;
import com.remaslover.authservice.repository.UserRepository;
import com.remaslover.authservice.service.RefreshTokenService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import reactor.test.StepVerifier;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
class RefreshTokenServiceIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    private RefreshTokenService refreshTokenService;

    @Autowired
    private RefreshTokenRepository refreshTokenRepository;

    @Autowired
    private UserRepository userRepository;

    @AfterEach
    void tearDown() {
        refreshTokenRepository.deleteAll().block();
        userRepository.deleteAll().block();
    }

    @Nested
    @DisplayName("Creating refresh token")
    class CreateRefreshToken {

        @Test
        @DisplayName("Successful creating and saving in db")
        void createRefreshToken_ShouldPersistInDatabase() {
            User user = createAndSaveUser(EMAIL);

            StepVerifier.create(refreshTokenService.createRefreshToken(user.getId()))
                    .assertNext(token -> {
                        assertThat(token.getId()).isNotNull();
                        assertThat(token.getUserId()).isEqualTo(user.getId());
                        assertThat(token.getToken()).isNotBlank();
                        assertThat(token.isRevoked()).isFalse();
                        assertThat(token.getExpiresAt()).isAfter(LocalDateTime.now());
                    })
                    .verifyComplete();

            Long tokenCount = refreshTokenRepository.findAll().count().block();
            assertThat(tokenCount).isEqualTo(1);
        }
    }

    @Nested
    @DisplayName("Update tokens (rotation)")
    class RefreshAccessToken {

        @Test
        @DisplayName("Valid token — success rotate")
        void refreshAccessToken_ValidToken_ShouldRotateTokens() {
            User user = createAndSaveUser(EMAIL);
            RefreshToken oldToken = refreshTokenService.createRefreshToken(user.getId()).block();

            StepVerifier.create(refreshTokenService.refreshAccessToken(oldToken.getToken()))
                    .assertNext(response -> {
                        assertThat(response.getAccessToken()).isNotBlank();
                        assertThat(response.getRefreshToken()).isNotEqualTo(oldToken.getToken());
                        assertThat(response.getExpiresIn()).isEqualTo(3600);
                    })
                    .verifyComplete();

            RefreshToken revokedToken = refreshTokenRepository.findById(oldToken.getId()).block();
            assertThat(revokedToken.isRevoked()).isTrue();

            Long activeTokenCount = refreshTokenRepository.findAll()
                    .filter(t -> !t.isRevoked())
                    .count()
                    .block();
            assertThat(activeTokenCount).isEqualTo(1);
        }

        @Test
        @DisplayName("Invalid token — error")
        void refreshAccessToken_InvalidToken_ShouldThrowException() {
            StepVerifier.create(refreshTokenService.refreshAccessToken("invalid-token"))
                    .expectError(InvalidTokenException.class)
                    .verify();
        }
    }

    @Nested
    @DisplayName("Revoke all user tokens")
    class RevokeAllUserTokens {

        @Test
        @DisplayName("All user's tokens are revoked")
        void revokeAllUserTokens_ShouldRevokeAll() {
            User user = createAndSaveUser(EMAIL);
            refreshTokenService.createRefreshToken(user.getId()).block();
            refreshTokenService.createRefreshToken(user.getId()).block();
            refreshTokenService.createRefreshToken(user.getId()).block();

            StepVerifier.create(refreshTokenService.revokeAllUserTokens(user.getId()))
                    .verifyComplete();

            Long revokedCount = refreshTokenRepository.findAll()
                    .filter(t -> t.isRevoked())
                    .count()
                    .block();
            assertThat(revokedCount).isEqualTo(3);
        }
    }

    private static final String EMAIL = "integration@example.com";

    private User createAndSaveUser(String email) {
        User user = User.builder()
                .email(email)
                .verified(true)
                .build();
        return userRepository.save(user).block();
    }
}
