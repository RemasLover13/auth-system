package com.remaslover.authservice.it.service;


import com.remaslover.authservice.handler.exception.EmailAlreadyExistsException;
import com.remaslover.authservice.handler.exception.VerificationCodeException;
import com.remaslover.authservice.it.config.AbstractIntegrationTest;
import com.remaslover.authservice.it.config.KafkaTestConsumer;
import com.remaslover.authservice.model.dto.request.LoginRequest;
import com.remaslover.authservice.model.dto.request.RegisterRequest;
import com.remaslover.authservice.model.dto.request.VerifyRequest;
import com.remaslover.authservice.model.entity.User;
import com.remaslover.authservice.repository.RefreshTokenRepository;
import com.remaslover.authservice.repository.UserRepository;
import com.remaslover.authservice.service.AuthService;
import com.remaslover.authservice.service.VerificationCodeService;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import reactor.test.StepVerifier;

import java.time.LocalDateTime;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.when;

@SpringBootTest
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class AuthServiceIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    private AuthService authService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private RefreshTokenRepository refreshTokenRepository;

    @Autowired
    private KafkaTestConsumer kafkaTestConsumer;

    @MockitoBean
    private VerificationCodeService verificationCodeService;

    private static final String EMAIL = "integration@example.com";
    private static final String CODE = "111222";
    private static final String WRONG_CODE = "999999";

    @BeforeEach
    void setUp() {
        kafkaTestConsumer.clear();

        when(verificationCodeService.generateCode()).thenReturn(CODE);
        when(verificationCodeService.matches(eq(CODE), anyString())).thenReturn(true);
        when(verificationCodeService.matches(eq(WRONG_CODE), anyString())).thenReturn(false);
        when(verificationCodeService.matches(argThat(arg -> arg != null && !arg.equals(CODE) && !arg.equals(WRONG_CODE)), anyString()))
                .thenReturn(false);
    }

    @AfterEach
    void tearDown() {
        refreshTokenRepository.deleteAll().block();
        userRepository.deleteAll().block();
    }

    @Nested
    @DisplayName("Registration of user")
    class Registration {

        @Test
        @DisplayName("Successful registration for new user")
        void registerNewUser_ShouldCreateUserAndSendKafkaEvent() {
            RegisterRequest request = new RegisterRequest(EMAIL);

            StepVerifier.create(authService.register(request))
                    .verifyComplete();

            User savedUser = userRepository.findByEmail(EMAIL).block();
            assertThat(savedUser).isNotNull();
            assertThat(savedUser.getEmail()).isEqualTo(EMAIL);
            assertThat(savedUser.isVerified()).isFalse();
            assertThat(savedUser.getVerificationCode()).isEqualTo(CODE);

            await().atMost(10, TimeUnit.SECONDS)
                    .untilAsserted(() -> {
                        assertThat(kafkaTestConsumer.getReceivedEvents())
                                .hasSize(1)
                                .first()
                                .satisfies(event -> {
                                    assertThat(event.getEmail()).isEqualTo(EMAIL);
                                    assertThat(event.getCode()).isEqualTo(CODE);
                                });
                    });
        }

        @Test
        @DisplayName("repeat register — update code")
        void registerExistingUnverifiedUser_ShouldUpdateCode() {
            authService.register(new RegisterRequest(EMAIL)).block();
            kafkaTestConsumer.clear();

            String newCode = "654321";
            when(verificationCodeService.generateCode()).thenReturn(newCode);
            when(verificationCodeService.matches(eq(newCode), anyString())).thenReturn(true);

            StepVerifier.create(authService.register(new RegisterRequest(EMAIL)))
                    .verifyComplete();

            User updatedUser = userRepository.findByEmail(EMAIL).block();
            assertThat(updatedUser.getVerificationCode()).isEqualTo(newCode);
            assertThat(updatedUser.isVerified()).isFalse();

            await().atMost(10, TimeUnit.SECONDS)
                    .untilAsserted(() -> {
                        assertThat(kafkaTestConsumer.getReceivedEvents())
                                .isNotEmpty()
                                .last()
                                .satisfies(event -> {
                                    assertThat(event.getCode()).isEqualTo(newCode);
                                    assertThat(event.getEmail()).isEqualTo(EMAIL);
                                });
                    });
        }

        @Test
        @DisplayName("Register existing verified user — error")
        void registerExistingVerifiedUser_ShouldThrowException() {
            User verifiedUser = User.builder()
                    .email(EMAIL)
                    .verified(true)
                    .verificationCode(null)
                    .codeExpiry(null)
                    .verifiedAt(LocalDateTime.now())
                    .build();
            userRepository.save(verifiedUser).block();

            StepVerifier.create(authService.register(new RegisterRequest(EMAIL)))
                    .expectError(EmailAlreadyExistsException.class)
                    .verify();

            assertThat(kafkaTestConsumer.getReceivedEvents()).isEmpty();
        }
    }

    @Nested
    @DisplayName("Verification")
    class Verification {

        @Test
        @DisplayName("Successful verification with correct code")
        void verifyWithCorrectCode_ShouldSucceed() {
            authService.register(new RegisterRequest(EMAIL)).block();

            VerifyRequest verifyRequest = new VerifyRequest(EMAIL, CODE);

            StepVerifier.create(authService.verify(verifyRequest))
                    .assertNext(response -> {
                        assertThat(response.getAccessToken()).isNotBlank();
                        assertThat(response.getRefreshToken()).isNotBlank();
                        assertThat(response.getExpiresIn()).isEqualTo(3600);
                    })
                    .verifyComplete();

            User verifiedUser = userRepository.findByEmail(EMAIL).block();
            assertThat(verifiedUser.isVerified()).isTrue();
            assertThat(verifiedUser.getVerificationCode()).isNull();
            assertThat(verifiedUser.getVerifiedAt()).isNotNull();
        }

        @Test
        @DisplayName("Successful verification with incorrect code — error")
        void verifyWithWrongCode_ShouldThrowException() {
            authService.register(new RegisterRequest(EMAIL)).block();

            VerifyRequest request = new VerifyRequest(EMAIL, WRONG_CODE);

            StepVerifier.create(authService.verify(request))
                    .expectError(VerificationCodeException.class)
                    .verify();

            User user = userRepository.findByEmail(EMAIL).block();
            assertThat(user.isVerified()).isFalse();
        }
    }

    @Nested
    @DisplayName("Login")
    class Login {

        @Test
        @DisplayName("Successful login for verified user")
        void loginVerifiedUser_ShouldReturnTokens() {
            authService.register(new RegisterRequest(EMAIL)).block();
            authService.verify(new VerifyRequest(EMAIL, CODE)).block();

            LoginRequest loginRequest = new LoginRequest(EMAIL);

            StepVerifier.create(authService.login(loginRequest))
                    .assertNext(response -> {
                        assertThat(response.getAccessToken()).isNotBlank();
                        assertThat(response.getRefreshToken()).isNotBlank();
                        assertThat(response.getExpiresIn()).isEqualTo(3600);
                    })
                    .verifyComplete();

            Long tokenCount = refreshTokenRepository.findAll()
                    .filter(t -> !t.isRevoked())
                    .count()
                    .block();
            assertThat(tokenCount).isEqualTo(1);
        }

        @Test
        @DisplayName("Login unverified user — error")
        void loginUnverifiedUser_ShouldThrowException() {
            authService.register(new RegisterRequest(EMAIL)).block();

            LoginRequest loginRequest = new LoginRequest(EMAIL);

            StepVerifier.create(authService.login(loginRequest))
                    .expectError(VerificationCodeException.class)
                    .verify();
        }
    }
}
