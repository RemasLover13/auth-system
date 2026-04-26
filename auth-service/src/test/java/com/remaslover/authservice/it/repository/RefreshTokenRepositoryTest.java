package com.remaslover.authservice.it.repository;

import com.remaslover.authservice.it.config.BaseRepositoryTest;
import com.remaslover.authservice.model.entity.RefreshToken;
import com.remaslover.authservice.model.entity.User;
import com.remaslover.authservice.repository.RefreshTokenRepository;
import com.remaslover.authservice.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.r2dbc.core.DatabaseClient;
import reactor.test.StepVerifier;

import java.time.LocalDateTime;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class RefreshTokenRepositoryTest extends BaseRepositoryTest {

    @Autowired
    private RefreshTokenRepository refreshTokenRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private DatabaseClient databaseClient;

    private User savedUser;
    private UUID userId;

    @BeforeEach
    void setUp() {
        databaseClient.sql("DELETE FROM refresh_tokens").then()
                .then(databaseClient.sql("DELETE FROM users").then())
                .block();

        User user = User.builder()
                .email("test@example.com")
                .verified(true)
                .build();
        savedUser = userRepository.save(user).block();
        userId = savedUser.getId();
    }

    @Nested
    @DisplayName("findByToken")
    class FindByToken {

        @Test
        @DisplayName("Token exists — returning RefreshToken")
        void findByToken_ExistingToken_ShouldReturnToken() {
            RefreshToken token = createRefreshToken("test-token-123", userId);
            refreshTokenRepository.save(token).block();

            StepVerifier.create(refreshTokenRepository.findByToken("test-token-123"))
                    .assertNext(found -> {
                        assertThat(found.getToken()).isEqualTo("test-token-123");
                        assertThat(found.getUserId()).isEqualTo(userId);
                        assertThat(found.isRevoked()).isFalse();
                    })
                    .verifyComplete();
        }

        @Test
        @DisplayName("Token doesnt exist — returning empty Mono")
        void findByToken_NonExistingToken_ShouldReturnEmpty() {
            StepVerifier.create(refreshTokenRepository.findByToken("non-existent"))
                    .verifyComplete();
        }
    }

    @Nested
    @DisplayName("revokeAllUserTokens")
    class RevokeAllUserTokens {

        @Test
        @DisplayName("Revoke all active tokens of user")
        void revokeAllUserTokens_MultipleActiveTokens_ShouldRevokeAll() {
            refreshTokenRepository.save(createRefreshToken("token-1", userId)).block();
            refreshTokenRepository.save(createRefreshToken("token-2", userId)).block();
            refreshTokenRepository.save(createRefreshToken("token-3", userId)).block();

            RefreshToken revokedToken = createRefreshToken("token-revoked", userId);
            revokedToken.setRevoked(true);
            refreshTokenRepository.save(revokedToken).block();

            StepVerifier.create(refreshTokenRepository.revokeAllUserTokens(userId))
                    .assertNext(updatedCount -> {
                        assertThat(updatedCount).isEqualTo(3);
                    })
                    .verifyComplete();

            Long revokedCount = refreshTokenRepository.findAll()
                    .filter(t -> t.getUserId().equals(userId) && t.isRevoked())
                    .count()
                    .block();
            assertThat(revokedCount).isEqualTo(4);
        }

        @Test
        @DisplayName("User doesn't have tokens — returning 0")
        void revokeAllUserTokens_NoTokens_ShouldReturnZero() {
            StepVerifier.create(refreshTokenRepository.revokeAllUserTokens(userId))
                    .assertNext(count -> assertThat(count).isZero())
                    .verifyComplete();
        }

        @Test
        @DisplayName("All tokens have already invoked — returning 0")
        void revokeAllUserTokens_AllAlreadyRevoked_ShouldReturnZero() {
            RefreshToken revoked1 = createRefreshToken("revoked-1", userId);
            revoked1.setRevoked(true);
            refreshTokenRepository.save(revoked1).block();

            StepVerifier.create(refreshTokenRepository.revokeAllUserTokens(userId))
                    .assertNext(count -> assertThat(count).isZero())
                    .verifyComplete();
        }
    }

    @Nested
    @DisplayName("CRUD operations")
    class CrudOperations {

        @Test
        @DisplayName("Saving new token")
        void save_NewToken_ShouldPersistWithGeneratedId() {
            RefreshToken token = RefreshToken.builder()
                    .token(UUID.randomUUID().toString())
                    .userId(userId)
                    .expiresAt(LocalDateTime.now().plusDays(7))
                    .revoked(false)
                    .build();

            RefreshToken saved = refreshTokenRepository.save(token).block();

            assertThat(saved.getId()).isNotNull();
            assertThat(saved.getToken()).isEqualTo(token.getToken());
            assertThat(saved.getUserId()).isEqualTo(userId);

            RefreshToken reloaded = refreshTokenRepository.findById(saved.getId()).block();
            assertThat(reloaded).isNotNull();
            assertThat(reloaded.getCreatedAt()).isNotNull();
        }

        @Test
        @DisplayName("Updating existing token (revoke)")
        void update_RevokeToken_ShouldPersistChanges() {
            RefreshToken token = createRefreshToken("to-revoke", userId);
            RefreshToken saved = refreshTokenRepository.save(token).block();

            RefreshToken reloaded = refreshTokenRepository.findById(saved.getId()).block();

            reloaded.setRevoked(true);
            refreshTokenRepository.save(reloaded).block();

            RefreshToken fromDb = refreshTokenRepository.findById(reloaded.getId()).block();
            assertThat(fromDb.isRevoked()).isTrue();
        }

        @Test
        @DisplayName("Deleting token")
        void delete_ExistingToken_ShouldRemoveFromDatabase() {
            RefreshToken token = createRefreshToken("to-delete", userId);
            RefreshToken saved = refreshTokenRepository.save(token).block();

            refreshTokenRepository.delete(saved).block();

            StepVerifier.create(refreshTokenRepository.findById(saved.getId()))
                    .verifyComplete();
        }

        @Test
        @DisplayName("Find by ID")
        void findById_ExistingToken_ShouldReturnToken() {
            RefreshToken token = createRefreshToken("find-by-id", userId);
            RefreshToken saved = refreshTokenRepository.save(token).block();

            StepVerifier.create(refreshTokenRepository.findById(saved.getId()))
                    .assertNext(found -> {
                        assertThat(found.getToken()).isEqualTo("find-by-id");
                        assertThat(found.getUserId()).isEqualTo(userId);
                    })
                    .verifyComplete();
        }
    }

    @Nested
    @DisplayName("Cascade delete")
    class CascadeDelete {

        @Test
        @DisplayName("By deleting user — tokens delete cascadingly")
        void deleteUser_ShouldCascadeDeleteTokens() {
            refreshTokenRepository.save(createRefreshToken("token-1", userId)).block();
            refreshTokenRepository.save(createRefreshToken("token-2", userId)).block();

            userRepository.delete(savedUser).block();

            Long tokenCount = refreshTokenRepository.findAll()
                    .filter(t -> t.getUserId().equals(userId))
                    .count()
                    .block();
            assertThat(tokenCount).isZero();
        }
    }


    private RefreshToken createRefreshToken(String token, UUID userId) {
        return RefreshToken.builder()
                .token(token)
                .userId(userId)
                .expiresAt(LocalDateTime.now().plusDays(7))
                .revoked(false)
                .build();
    }
}
