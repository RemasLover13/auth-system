package com.remaslover.authservice.module.service;

import com.remaslover.authservice.handler.exception.EmailAlreadyExistsException;
import com.remaslover.authservice.handler.exception.UserNotFoundException;
import com.remaslover.authservice.handler.exception.VerificationCodeException;
import com.remaslover.authservice.kafka.EmailVerificationProducer;
import com.remaslover.authservice.model.dto.request.LoginRequest;
import com.remaslover.authservice.model.dto.request.RegisterRequest;
import com.remaslover.authservice.model.dto.request.VerifyRequest;
import com.remaslover.authservice.model.entity.RefreshToken;
import com.remaslover.authservice.model.entity.User;
import com.remaslover.authservice.model.event.EmailVerificationEvent;
import com.remaslover.authservice.repository.RefreshTokenRepository;
import com.remaslover.authservice.repository.UserRepository;
import com.remaslover.authservice.security.JwtTokenProvider;
import com.remaslover.authservice.service.RefreshTokenService;
import com.remaslover.authservice.service.VerificationCodeService;
import com.remaslover.authservice.service.impl.AuthServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.kafka.support.SendResult;
import org.springframework.transaction.reactive.TransactionalOperator;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

import java.time.LocalDateTime;
import java.util.UUID;

import static org.assertj.core.api.AssertionsForClassTypes.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
public class AuthServiceImplTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private RefreshTokenService refreshTokenService;

    @Mock
    private VerificationCodeService codeService;

    @Mock
    private EmailVerificationProducer kafkaProducer;

    @Mock
    private JwtTokenProvider jwtTokenProvider;

    @Mock
    private TransactionalOperator transactionalOperator;

    @Mock
    private RefreshTokenRepository refreshTokenRepository;

    @InjectMocks
    private AuthServiceImpl authService;

    private static final String EMAIL = "test@example.com";
    private static final String CODE = "123456";
    private static final UUID USER_ID = UUID.fromString("12345678-1234-1234-1234-123456789abc");

    @BeforeEach
    void setUp() {
        when(transactionalOperator.transactional(any(Mono.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
    }

    private User createUnverifiedUser() {
        return User.builder()
                .id(USER_ID)
                .email(EMAIL)
                .verified(false)
                .verificationCode(CODE)
                .codeExpiry(LocalDateTime.now().plusMinutes(15))
                .build();
    }

    private User createVerifiedUser() {
        return User.builder()
                .id(USER_ID)
                .email(EMAIL)
                .verified(true)
                .verificationCode(null)
                .codeExpiry(null)
                .verifiedAt(LocalDateTime.now())
                .build();
    }

    private RefreshToken createRefreshToken() {
        return RefreshToken.builder()
                .id(UUID.randomUUID())
                .token(UUID.randomUUID().toString())
                .userId(USER_ID)
                .expiresAt(LocalDateTime.now().plusDays(7))
                .revoked(false)
                .build();
    }


    @Test
    void register_NewUser_Success() {
        RegisterRequest request = new RegisterRequest(EMAIL);
        User newUser = createUnverifiedUser();

        when(codeService.generateCode()).thenReturn(CODE);
        when(userRepository.findByEmail(EMAIL)).thenReturn(Mono.empty());
        when(userRepository.save(any(User.class))).thenReturn(Mono.just(newUser));
        when(kafkaProducer.send(any(EmailVerificationEvent.class)))
                .thenReturn(Mono.just(mock(SendResult.class)));

        StepVerifier.create(authService.register(request))
                .verifyComplete();

        verify(userRepository).save(argThat(user ->
                user.getEmail().equals(EMAIL) &&
                        !user.isVerified() &&
                        user.getVerificationCode().equals(CODE)
        ));
        verify(kafkaProducer).send(argThat(event ->
                event.getEmail().equals(EMAIL) &&
                        event.getCode().equals(CODE)
        ));
    }

    @Test
    void register_ExistingUnverifiedUser_UpdatesCode() {
        RegisterRequest request = new RegisterRequest(EMAIL);
        User existingUser = createUnverifiedUser();

        when(codeService.generateCode()).thenReturn("654321");
        when(userRepository.findByEmail(EMAIL)).thenReturn(Mono.just(existingUser));
        when(userRepository.save(any(User.class))).thenReturn(Mono.just(existingUser));
        when(kafkaProducer.send(any())).thenReturn(Mono.just(mock(SendResult.class)));

        StepVerifier.create(authService.register(request))
                .verifyComplete();

        assertThat(existingUser.getVerificationCode()).isEqualTo("654321");
    }

    @Test
    void register_ExistingVerifiedUser_ThrowsException() {
        RegisterRequest request = new RegisterRequest(EMAIL);
        User verifiedUser = createVerifiedUser();

        when(codeService.generateCode()).thenReturn(CODE);
        when(userRepository.findByEmail(EMAIL)).thenReturn(Mono.just(verifiedUser));

        StepVerifier.create(authService.register(request))
                .expectError(EmailAlreadyExistsException.class)
                .verify();

        verify(userRepository, never()).save(any());
        verify(kafkaProducer, never()).send(any());
    }


    @Test
    void verify_CorrectCode_Success() {
        VerifyRequest request = new VerifyRequest(EMAIL, CODE);
        User unverifiedUser = createUnverifiedUser();
        String accessToken = "access.token.here";
        RefreshToken refreshToken = createRefreshToken();

        when(userRepository.findByEmail(EMAIL)).thenReturn(Mono.just(unverifiedUser));
        when(codeService.matches(CODE, unverifiedUser.getVerificationCode())).thenReturn(true);
        when(userRepository.save(any(User.class))).thenReturn(Mono.just(unverifiedUser));
        when(jwtTokenProvider.generateAccessToken(any(User.class))).thenReturn(accessToken);
        when(refreshTokenService.createRefreshToken(any(UUID.class)))
                .thenReturn(Mono.just(refreshToken));

        StepVerifier.create(authService.verify(request))
                .assertNext(response -> {
                    assertThat(response.getAccessToken()).isEqualTo(accessToken);
                    assertThat(response.getRefreshToken()).isEqualTo(refreshToken.getToken());
                    assertThat(response.getExpiresIn()).isEqualTo(3600);
                })
                .verifyComplete();

        assertThat(unverifiedUser.isVerified()).isTrue();
        assertThat(unverifiedUser.getVerificationCode()).isNull();
        assertThat(unverifiedUser.getVerifiedAt()).isNotNull();
    }

    @Test
    void verify_WrongCode_ThrowsException() {
        VerifyRequest request = new VerifyRequest(EMAIL, "wrong-code");
        User user = createUnverifiedUser();

        when(userRepository.findByEmail(EMAIL)).thenReturn(Mono.just(user));
        when(codeService.matches("wrong-code", user.getVerificationCode())).thenReturn(false);

        StepVerifier.create(authService.verify(request))
                .expectError(VerificationCodeException.class)
                .verify();

        assertThat(user.isVerified()).isFalse();
    }

    @Test
    void verify_ExpiredCode_ThrowsException() {
        VerifyRequest request = new VerifyRequest(EMAIL, CODE);
        User user = createUnverifiedUser();
        user.setCodeExpiry(LocalDateTime.now().minusMinutes(1)); // код истёк

        when(userRepository.findByEmail(EMAIL)).thenReturn(Mono.just(user));
        when(codeService.matches(CODE, user.getVerificationCode())).thenReturn(true);

        StepVerifier.create(authService.verify(request))
                .expectError(VerificationCodeException.class)
                .verify();
    }


    @Test
    void login_VerifiedUser_Success() {
        LoginRequest request = new LoginRequest(EMAIL);
        User verifiedUser = createVerifiedUser();
        String accessToken = "access.token.here";
        RefreshToken refreshToken = createRefreshToken();

        when(userRepository.findByEmail(EMAIL)).thenReturn(Mono.just(verifiedUser));
        when(refreshTokenService.revokeAllUserTokens(any(UUID.class)))
                .thenReturn(Mono.empty());
        when(refreshTokenRepository.save(any(RefreshToken.class)))
                .thenReturn(Mono.just(refreshToken));
        when(jwtTokenProvider.generateAccessToken(verifiedUser)).thenReturn(accessToken);

        StepVerifier.create(authService.login(request))
                .assertNext(response -> {
                    assertThat(response.getAccessToken()).isEqualTo(accessToken);
                    assertThat(response.getRefreshToken()).isEqualTo(refreshToken.getToken());
                    assertThat(response.getExpiresIn()).isEqualTo(3600);
                })
                .verifyComplete();

        verify(refreshTokenService).revokeAllUserTokens(any(UUID.class));
        verify(refreshTokenRepository).save(any(RefreshToken.class));
    }

    @Test
    void login_UnverifiedUser_ThrowsException() {
        LoginRequest request = new LoginRequest(EMAIL);
        User unverifiedUser = createUnverifiedUser();

        when(userRepository.findByEmail(EMAIL)).thenReturn(Mono.just(unverifiedUser));

        StepVerifier.create(authService.login(request))
                .expectError(VerificationCodeException.class)
                .verify();

        verify(refreshTokenService, never()).revokeAllUserTokens(any());
        verify(refreshTokenRepository, never()).save(any());
    }

    @Test
    void login_NonExistentUser_ThrowsException() {
        LoginRequest request = new LoginRequest("unknown@example.com");

        when(userRepository.findByEmail("unknown@example.com")).thenReturn(Mono.empty());

        StepVerifier.create(authService.login(request))
                .expectError(UserNotFoundException.class)
                .verify();
    }

}
