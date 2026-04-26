package com.remaslover.authservice.controller;

import com.remaslover.authservice.model.dto.request.LoginRequest;
import com.remaslover.authservice.model.dto.request.RefreshRequest;
import com.remaslover.authservice.model.dto.request.RegisterRequest;
import com.remaslover.authservice.model.dto.request.VerifyRequest;
import com.remaslover.authservice.model.dto.response.AuthResponse;
import com.remaslover.authservice.service.AuthService;
import com.remaslover.authservice.service.RefreshTokenService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import reactor.core.publisher.Mono;

import java.util.Map;


@Slf4j
@RestController
@RequestMapping("/v1/auth")
@RequiredArgsConstructor
public class AuthRestController {

    private final AuthService authService;
    private final RefreshTokenService refreshTokenService;

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public Mono<Map<String, String>> register(@Valid @RequestBody RegisterRequest request) {
        log.info("Registration request for email: {}", request.getEmail());

        return authService.register(request)
                .thenReturn(Map.of(
                        "message", "Verification code sent to " + request.getEmail(),
                        "status", "pending"
                ));
    }

    @PostMapping("/verify")
    @ResponseStatus(HttpStatus.OK)
    public Mono<AuthResponse> verify(@Valid @RequestBody VerifyRequest request) {
        log.info("Verification attempt for email: {}", request.getEmail());

        return authService.verify(request)
                .doOnSuccess(response -> log.info("User verified successfully: {}", request.getEmail()));
    }

    @PostMapping("/refresh")
    public Mono<AuthResponse> refresh(@Valid @RequestBody RefreshRequest request) {
        log.debug("Refresh token request");

        return refreshTokenService.refreshAccessToken(request.getRefreshToken());
    }

    @PostMapping("/login")
    @ResponseStatus(HttpStatus.OK)
    public Mono<AuthResponse> login(@Valid @RequestBody LoginRequest request) {
        log.info("Login request for email: {}", request.getEmail());
        return authService.login(request);
    }

}