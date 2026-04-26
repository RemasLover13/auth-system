package com.remaslover.authservice.service.impl;

import com.remaslover.authservice.handler.exception.EmailAlreadyExistsException;
import com.remaslover.authservice.handler.exception.UserNotFoundException;
import com.remaslover.authservice.handler.exception.VerificationCodeException;
import com.remaslover.authservice.kafka.EmailVerificationProducer;
import com.remaslover.authservice.model.dto.request.LoginRequest;
import com.remaslover.authservice.model.dto.request.RegisterRequest;
import com.remaslover.authservice.model.dto.request.VerifyRequest;
import com.remaslover.authservice.model.dto.response.AuthResponse;
import com.remaslover.authservice.model.entity.RefreshToken;
import com.remaslover.authservice.model.entity.User;
import com.remaslover.authservice.model.event.EmailVerificationEvent;
import com.remaslover.authservice.repository.RefreshTokenRepository;
import com.remaslover.authservice.repository.UserRepository;
import com.remaslover.authservice.security.JwtTokenProvider;
import com.remaslover.authservice.service.AuthService;
import com.remaslover.authservice.service.RefreshTokenService;
import com.remaslover.authservice.service.VerificationCodeService;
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
public class AuthServiceImpl implements AuthService {

    @Value("${jwt.refresh-token-ttl:604800}")
    private long refreshTokenTtl;


    private final UserRepository userRepository;
    private final RefreshTokenService refreshTokenService;
    private final VerificationCodeService codeService;
    private final EmailVerificationProducer kafkaProducer;
    private final JwtTokenProvider jwtTokenProvider;
    private final TransactionalOperator transactionalOperator;
    private final RefreshTokenRepository refreshTokenRepository;


    @Override
    public Mono<Void> register(RegisterRequest request) {
        String email = request.getEmail();
        String code = codeService.generateCode();
        LocalDateTime expiry = LocalDateTime.now().plusMinutes(15);

        return transactionalOperator.transactional(
                userRepository.findByEmail(email)
                        .flatMap(existingUser -> {
                            log.info("Found existing user: {}", existingUser.getEmail());
                            if (existingUser.isVerified()) {
                                return Mono.error(new EmailAlreadyExistsException(
                                        "Email already registered and verified. Please login."
                                ));
                            }
                            existingUser.setVerificationCode(code);
                            existingUser.setCodeExpiry(expiry);
                            return userRepository.save(existingUser);
                        })
                        .switchIfEmpty(Mono.defer(() -> {
                            log.info("Creating new user for email: {}", email);
                            User newUser = User.builder()
                                    .email(email)
                                    .verified(false)
                                    .verificationCode(code)
                                    .codeExpiry(expiry)
                                    .build();
                            return userRepository.save(newUser);
                        }))
                        .flatMap(user -> sendVerificationCode(user, code))
                        .doOnSuccess(v -> log.info("Registration completed for: {}", email))
                        .doOnError(error -> log.error("Registration failed: {}", error.getMessage()))
        );
    }

    private Mono<Void> sendVerificationCode(User user, String code) {
        EmailVerificationEvent event = EmailVerificationEvent.of(user.getEmail(), code);

        return kafkaProducer.send(event)
                .doOnSuccess(result -> log.info("Verification code sent for: {}", user.getEmail()))
                .doOnError(error -> log.error("Failed to send verification code: {}", error.getMessage()))
                .then();
    }

    @Override
    public Mono<AuthResponse> verify(VerifyRequest request) {
        String email = request.getEmail();
        String providedCode = request.getCode();

        return transactionalOperator.transactional(
                userRepository.findByEmail(email)
                        .switchIfEmpty(Mono.error(new UserNotFoundException("No registration found for this email. Please register first.")))
                        .flatMap(user -> {
                            if (user.isVerified()) {
                                return Mono.error(new VerificationCodeException("Email already verified"));
                            }

                            if (!codeService.matches(providedCode, user.getVerificationCode())) {
                                log.warn("Invalid verification code attempt for: {}", email);
                                return Mono.error(new VerificationCodeException("Invalid verification code"));
                            }

                            if (user.isCodeExpired()) {
                                log.warn("Expired verification code attempt for: {}", email);
                                return Mono.error(new VerificationCodeException("Verification code expired. Please request a new code."));
                            }

                            log.info("User verified successfully: {}", email);
                            user.setVerified(true);
                            user.setVerificationCode(null);
                            user.setCodeExpiry(null);
                            user.setVerifiedAt(LocalDateTime.now());

                            return userRepository.save(user);
                        })
                        .flatMap(this::generateAuthResponse)
                        .doOnSuccess(response -> log.info("Auth tokens generated for: {}", email))
                        .doOnError(error -> log.error("Verification failed: {}", error.getMessage()))
        );
    }

    @Override
    public Mono<AuthResponse> login(LoginRequest request) {
        String email = request.getEmail();

        return transactionalOperator.transactional(
                userRepository.findByEmail(email)
                        .switchIfEmpty(Mono.error(new UserNotFoundException("No account found. Please register first")))
                        .flatMap(user -> {
                            if (!user.isVerified()) {
                                return Mono.error(new VerificationCodeException(
                                        "Email not verified. Please check your email for verification code."
                                ));
                            }

                            log.info("User logged in successfully: {}", email);

                            return refreshTokenService.revokeAllUserTokens(user.getId())
                                    .then(createNewRefreshToken(user))
                                    .flatMap(refreshToken -> {
                                        String accessToken = jwtTokenProvider.generateAccessToken(user);
                                        return Mono.just(AuthResponse.builder()
                                                .accessToken(accessToken)
                                                .refreshToken(refreshToken.getToken())
                                                .expiresIn(3600)
                                                .build());
                                    });
                        })
                        .doOnSuccess(response -> log.info("Login completed for: {}", email))
                        .doOnError(error -> log.error("Login failed: {}", error.getMessage()))
        );
    }

    private Mono<RefreshToken> createNewRefreshToken(User user) {
        RefreshToken token = RefreshToken.builder()
                .token(UUID.randomUUID().toString())
                .userId(user.getId())
                .expiresAt(LocalDateTime.now().plusSeconds(refreshTokenTtl))
                .revoked(false)
                .build();

        return refreshTokenRepository.save(token)
                .doOnSuccess(saved -> log.info("Created new refresh token for user: {}", user.getEmail()));
    }


    private Mono<AuthResponse> generateAuthResponse(User user) {
        String accessToken = jwtTokenProvider.generateAccessToken(user);

        return refreshTokenService.createRefreshToken(user.getId())
                .map(refreshToken -> AuthResponse.builder()
                        .accessToken(accessToken)
                        .refreshToken(refreshToken.getToken())
                        .expiresIn(3600)
                        .build());
    }
}