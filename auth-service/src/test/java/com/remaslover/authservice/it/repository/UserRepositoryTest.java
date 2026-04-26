package com.remaslover.authservice.it.repository;

import com.remaslover.authservice.it.config.BaseRepositoryTest;
import com.remaslover.authservice.model.entity.User;
import com.remaslover.authservice.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.r2dbc.core.DatabaseClient;
import reactor.test.StepVerifier;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;

class UserRepositoryTest extends BaseRepositoryTest {

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private DatabaseClient databaseClient;

    private static final String EMAIL = "test@example.com";

    @BeforeEach
    void setUp() {
        databaseClient.sql("DELETE FROM refresh_tokens").then()
                .then(databaseClient.sql("DELETE FROM users").then())
                .block();
    }

    @Nested
    @DisplayName("findByEmail")
    class FindByEmail {

        @Test
        @DisplayName("User already exists — returning User")
        void findByEmail_ExistingUser_ShouldReturnUser() {
            User user = createUnverifiedUser(EMAIL);
            userRepository.save(user).block();

            StepVerifier.create(userRepository.findByEmail(EMAIL))
                    .assertNext(found -> {
                        assertThat(found.getId()).isEqualTo(user.getId());
                        assertThat(found.getEmail()).isEqualTo(EMAIL);
                        assertThat(found.isVerified()).isFalse();
                        assertThat(found.getVerificationCode()).isEqualTo("111222");
                    })
                    .verifyComplete();
        }

        @Test
        @DisplayName("User doesnt exist — returning empty Mono")
        void findByEmail_NonExistingUser_ShouldReturnEmpty() {
            StepVerifier.create(userRepository.findByEmail("nonexistent@example.com"))
                    .verifyComplete();
        }

        @Test
        @DisplayName("find by email — case sensitive")
        void findByEmail_DifferentCase_ShouldReturnEmpty() {
            User user = createUnverifiedUser(EMAIL);
            userRepository.save(user).block();

            StepVerifier.create(userRepository.findByEmail("TEST@EXAMPLE.COM"))
                    .verifyComplete();
        }
    }

    @Nested
    @DisplayName("findExpiredUnverifiedUsers")
    class FindExpiredUnverifiedUsers {

        @Test
        @DisplayName("There are expired unverified users — returning them")
        void findExpiredUnverifiedUsers_WithExpired_ShouldReturnUsers() {
            User expiredUser = User.builder()
                    .email("expired@example.com")
                    .verified(false)
                    .verificationCode("123456")
                    .codeExpiry(LocalDateTime.now().minusDays(1)) // вчера
                    .build();

            User activeUser = User.builder()
                    .email("active@example.com")
                    .verified(false)
                    .verificationCode("654321")
                    .codeExpiry(LocalDateTime.now().plusMinutes(15)) // ещё активен
                    .build();

            User verifiedUser = User.builder()
                    .email("verified@example.com")
                    .verified(true)
                    .verificationCode(null)
                    .codeExpiry(null)
                    .build();

            userRepository.save(expiredUser).block();
            userRepository.save(activeUser).block();
            userRepository.save(verifiedUser).block();

            StepVerifier.create(userRepository.findExpiredUnverifiedUsers())
                    .assertNext(user -> {
                        assertThat(user.getEmail()).isEqualTo("expired@example.com");
                        assertThat(user.isCodeExpired()).isTrue();
                    })
                    .verifyComplete();
        }

        @Test
        @DisplayName("There are not expired users — returning empty Flux")
        void findExpiredUnverifiedUsers_NoExpired_ShouldReturnEmpty() {
            User activeUser = User.builder()
                    .email("active@example.com")
                    .verified(false)
                    .verificationCode("123456")
                    .codeExpiry(LocalDateTime.now().plusHours(1))
                    .build();

            userRepository.save(activeUser).block();

            StepVerifier.create(userRepository.findExpiredUnverifiedUsers())
                    .verifyComplete();
        }
    }

    @Nested
    @DisplayName("CRUD operations")
    class CrudOperations {

        @Test
        @DisplayName("Saving new user")
        void save_NewUser_ShouldPersist() {
            User user = createUnverifiedUser("save-test@example.com");

            StepVerifier.create(userRepository.save(user))
                    .assertNext(saved -> {
                        assertThat(saved.getId()).isNotNull();
                        assertThat(saved.getEmail()).isEqualTo("save-test@example.com");
                    })
                    .verifyComplete();

            User fromDb = userRepository.findById(user.getId()).block();
            assertThat(fromDb).isNotNull();
            assertThat(fromDb.getCreatedAt()).isNotNull();
        }

        @Test
        @DisplayName("Updating existing user")
        void update_ExistingUser_ShouldModify() {
            User user = createUnverifiedUser(EMAIL);
            User saved = userRepository.save(user).block();

            User reloaded = userRepository.findById(saved.getId()).block();

            reloaded.setVerified(true);
            reloaded.setVerificationCode(null);
            reloaded.setCodeExpiry(null);
            reloaded.setVerifiedAt(LocalDateTime.now());

            StepVerifier.create(userRepository.save(reloaded))
                    .assertNext(updated -> {
                        assertThat(updated.isVerified()).isTrue();
                        assertThat(updated.getVerificationCode()).isNull();
                        assertThat(updated.getVerifiedAt()).isNotNull();
                    })
                    .verifyComplete();
        }

        @Test
        @DisplayName("Deleting user")
        void delete_ExistingUser_ShouldRemove() {
            User user = createUnverifiedUser(EMAIL);
            userRepository.save(user).block();

            userRepository.delete(user).block();

            StepVerifier.create(userRepository.findByEmail(EMAIL))
                    .verifyComplete();
        }

        @Test
        @DisplayName("finding by ID")
        void findById_ExistingUser_ShouldReturnUser() {
            User user = createUnverifiedUser(EMAIL);
            User saved = userRepository.save(user).block();

            StepVerifier.create(userRepository.findById(saved.getId()))
                    .assertNext(found -> {
                        assertThat(found.getEmail()).isEqualTo(EMAIL);
                    })
                    .verifyComplete();
        }
    }


    private User createUnverifiedUser(String email) {
        return User.builder()
                .email(email)
                .verified(false)
                .verificationCode("111222")
                .codeExpiry(LocalDateTime.now().plusMinutes(15))
                .build();
    }
}
