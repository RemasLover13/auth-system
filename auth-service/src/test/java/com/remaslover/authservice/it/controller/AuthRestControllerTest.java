package com.remaslover.authservice.it.controller;

import com.remaslover.authservice.controller.AuthRestController;
import com.remaslover.authservice.handler.exception.*;
import com.remaslover.authservice.model.dto.request.LoginRequest;
import com.remaslover.authservice.model.dto.request.RefreshRequest;
import com.remaslover.authservice.model.dto.request.RegisterRequest;
import com.remaslover.authservice.model.dto.request.VerifyRequest;
import com.remaslover.authservice.model.dto.response.AuthResponse;
import com.remaslover.authservice.security.JwtAuthenticationFilter;
import com.remaslover.authservice.security.JwtTokenProvider;
import com.remaslover.authservice.service.AuthService;
import com.remaslover.authservice.service.RefreshTokenService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.r2dbc.autoconfigure.R2dbcAutoConfiguration;
import org.springframework.boot.webflux.test.autoconfigure.WebFluxTest;
import org.springframework.boot.webtestclient.autoconfigure.AutoConfigureWebTestClient;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.FilterType;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.reactive.server.WebTestClient;
import reactor.core.publisher.Mono;
import static org.assertj.core.api.AssertionsForClassTypes.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@WebFluxTest(
        controllers = AuthRestController.class,
        excludeFilters = @ComponentScan.Filter(
                type = FilterType.ASSIGNABLE_TYPE,
                classes = {
                        JwtAuthenticationFilter.class,
                        JwtTokenProvider.class
                }
        ),
        excludeAutoConfiguration = {
                R2dbcAutoConfiguration.class,
        }
)
@AutoConfigureWebTestClient
class AuthRestControllerTest {

    @Autowired
    private WebTestClient webTestClient;

    @MockitoBean
    private AuthService authService;

    @MockitoBean
    private RefreshTokenService refreshTokenService;

    private static final String BASE_URL = "/v1/auth";
    private static final String EMAIL = "test@example.com";

    @Nested
    @DisplayName("POST /v1/auth/register")
    class Register {

        @Test
        @DisplayName("Successful register — 202 Accepted")
        void register_ValidRequest_ShouldReturn202() {
            RegisterRequest request = new RegisterRequest(EMAIL);

            when(authService.register(any(RegisterRequest.class)))
                    .thenReturn(Mono.empty());

            webTestClient.post()
                    .uri(BASE_URL + "/register")
                    .contentType(MediaType.APPLICATION_JSON)
                    .bodyValue(request)
                    .exchange()
                    .expectStatus().isAccepted()
                    .expectBody()
                    .jsonPath("$.message").isEqualTo("Verification code sent to " + EMAIL)
                    .jsonPath("$.status").isEqualTo("pending");
        }

        @Test
        @DisplayName("Registration without email — 400 Bad Request")
        void register_MissingEmail_ShouldReturn400() {
            RegisterRequest request = new RegisterRequest();
            request.setEmail(null);

            webTestClient.post()
                    .uri(BASE_URL + "/register")
                    .contentType(MediaType.APPLICATION_JSON)
                    .bodyValue(request)
                    .exchange()
                    .expectStatus().isBadRequest()
                    .expectBody()
                    .jsonPath("$.error").isEqualTo("VALIDATION_ERROR")
                    .jsonPath("$.message").value(value ->
                            assertThat((String) value).contains("email"));
        }

        @Test
        @DisplayName("Email already exists — 409 Conflict")
        void register_EmailAlreadyExists_ShouldReturn409() {
            RegisterRequest request = new RegisterRequest(EMAIL);

            when(authService.register(any(RegisterRequest.class)))
                    .thenReturn(Mono.error(new EmailAlreadyExistsException(
                            "Email already registered and verified. Please login."
                    )));

            webTestClient.post()
                    .uri(BASE_URL + "/register")
                    .contentType(MediaType.APPLICATION_JSON)
                    .bodyValue(request)
                    .exchange()
                    .expectStatus().isEqualTo(409)
                    .expectBody()
                    .jsonPath("$.error").isEqualTo("EMAIL_CONFLICT")
                    .jsonPath("$.message").isEqualTo(
                            "Email already registered and verified. Please login."
                    );
        }
    }

    @Nested
    @DisplayName("POST /v1/auth/verify")
    class Verify {

        @Test
        @DisplayName("Successful verification — 200 OK with tokens")
        void verify_ValidCode_ShouldReturn200WithTokens() {
            VerifyRequest request = new VerifyRequest(EMAIL, "123456");
            AuthResponse expectedResponse = AuthResponse.builder()
                    .accessToken("access.token.here")
                    .refreshToken("refresh.token.here")
                    .expiresIn(3600)
                    .build();

            when(authService.verify(any(VerifyRequest.class)))
                    .thenReturn(Mono.just(expectedResponse));

            // Используем expectBody(Class) вместо jsonPath
            webTestClient.post()
                    .uri(BASE_URL + "/verify")
                    .contentType(MediaType.APPLICATION_JSON)
                    .bodyValue(request)
                    .exchange()
                    .expectStatus().isOk()
                    .expectBody(AuthResponse.class)
                    .value(response -> {
                        assertThat(response.getAccessToken()).isEqualTo("access.token.here");
                        assertThat(response.getRefreshToken()).isEqualTo("refresh.token.here");
                        assertThat(response.getExpiresIn()).isEqualTo(3600);
                    });
        }

        @Test
        @DisplayName("Wrong code — 400 Bad Request")
        void verify_WrongCode_ShouldReturn400() {
            VerifyRequest request = new VerifyRequest(EMAIL, "wrong-code");

            when(authService.verify(any(VerifyRequest.class)))
                    .thenReturn(Mono.error(new VerificationCodeException("Invalid verification code")));

            webTestClient.post()
                    .uri(BASE_URL + "/verify")
                    .contentType(MediaType.APPLICATION_JSON)
                    .bodyValue(request)
                    .exchange()
                    .expectStatus().isBadRequest()
                    .expectBody()
                    .jsonPath("$.error").isEqualTo("VALIDATION_ERROR")
                    .jsonPath("$.message").isEqualTo("Validation failed: code: Verification code must be 6 digits");
        }

        @Test
        @DisplayName("Expired code — 400 Bad Request")
        void verify_ExpiredCode_ShouldReturn400() {
            VerifyRequest request = new VerifyRequest(EMAIL, "123456");

            when(authService.verify(any(VerifyRequest.class)))
                    .thenReturn(Mono.error(new VerificationCodeException(
                            "Verification code expired. Please request a new code."
                    )));

            webTestClient.post()
                    .uri(BASE_URL + "/verify")
                    .contentType(MediaType.APPLICATION_JSON)
                    .bodyValue(request)
                    .exchange()
                    .expectStatus().isBadRequest()
                    .expectBody()
                    .jsonPath("$.error").isEqualTo("VERIFICATION_ERROR")
                    .jsonPath("$.message").value(value ->
                            assertThat((String) value).contains("expired"));
        }

        @Test
        @DisplayName("User not found — 404 Not Found")
        void verify_UserNotFound_ShouldReturn404() {
            VerifyRequest request = new VerifyRequest("unknown@example.com", "123456");

            when(authService.verify(any(VerifyRequest.class)))
                    .thenReturn(Mono.error(new UserNotFoundException(
                            "No registration found for this email. Please register first."
                    )));

            webTestClient.post()
                    .uri(BASE_URL + "/verify")
                    .contentType(MediaType.APPLICATION_JSON)
                    .bodyValue(request)
                    .exchange()
                    .expectStatus().isNotFound()
                    .expectBody()
                    .jsonPath("$.error").isEqualTo("USER_NOT_FOUND");
        }
    }

    @Nested
    @DisplayName("POST /v1/auth/login")
    class Login {

        @Test
        @DisplayName("Successful login — 200 OK with tokens")
        void login_ValidCredentials_ShouldReturn200() {
            LoginRequest request = new LoginRequest(EMAIL);
            AuthResponse expectedResponse = AuthResponse.builder()
                    .accessToken("login.access.token")
                    .refreshToken("login.refresh.token")
                    .expiresIn(3600)
                    .build();

            when(authService.login(any(LoginRequest.class)))
                    .thenReturn(Mono.just(expectedResponse));

            webTestClient.post()
                    .uri(BASE_URL + "/login")
                    .contentType(MediaType.APPLICATION_JSON)
                    .bodyValue(request)
                    .exchange()
                    .expectStatus().isOk()
                    .expectBody(AuthResponse.class)
                    .value(response -> {
                        assertThat(response.getAccessToken()).isEqualTo("login.access.token");
                        assertThat(response.getRefreshToken()).isEqualTo("login.refresh.token");
                        assertThat(response.getExpiresIn()).isEqualTo(3600);
                    });
        }

        @Test
        @DisplayName("User not found — 404 Not Found")
        void login_UserNotFound_ShouldReturn404() {
            LoginRequest request = new LoginRequest("unknown@example.com");

            when(authService.login(any(LoginRequest.class)))
                    .thenReturn(Mono.error(new UserNotFoundException(
                            "No account found. Please register first"
                    )));

            webTestClient.post()
                    .uri(BASE_URL + "/login")
                    .contentType(MediaType.APPLICATION_JSON)
                    .bodyValue(request)
                    .exchange()
                    .expectStatus().isNotFound()
                    .expectBody()
                    .jsonPath("$.error").isEqualTo("USER_NOT_FOUND");
        }

        @Test
        @DisplayName("Unverified email — 400 Bad Request")
        void login_UnverifiedEmail_ShouldReturn400() {
            LoginRequest request = new LoginRequest(EMAIL);

            when(authService.login(any(LoginRequest.class)))
                    .thenReturn(Mono.error(new VerificationCodeException(
                            "Email not verified. Please check your email for verification code."
                    )));

            webTestClient.post()
                    .uri(BASE_URL + "/login")
                    .contentType(MediaType.APPLICATION_JSON)
                    .bodyValue(request)
                    .exchange()
                    .expectStatus().isBadRequest()
                    .expectBody()
                    .jsonPath("$.error").isEqualTo("VERIFICATION_ERROR");
        }
    }

    @Nested
    @DisplayName("POST /v1/auth/refresh")
    class Refresh {

        @Test
        @DisplayName("Successful refresh tokens — 200 OK")
        void refresh_ValidToken_ShouldReturn200() {
            RefreshRequest request = new RefreshRequest("valid-refresh-token");
            AuthResponse expectedResponse = AuthResponse.builder()
                    .accessToken("new.access.token")
                    .refreshToken("new.refresh.token")
                    .expiresIn(3600)
                    .build();

            when(refreshTokenService.refreshAccessToken("valid-refresh-token"))
                    .thenReturn(Mono.just(expectedResponse));

            webTestClient.post()
                    .uri(BASE_URL + "/refresh")
                    .contentType(MediaType.APPLICATION_JSON)
                    .bodyValue(request)
                    .exchange()
                    .expectStatus().isOk()
                    .expectBody(AuthResponse.class)
                    .value(response -> {
                        assertThat(response.getAccessToken()).isEqualTo("new.access.token");
                        assertThat(response.getRefreshToken()).isEqualTo("new.refresh.token");
                        assertThat(response.getExpiresIn()).isEqualTo(3600);
                    });
        }

        @Test
        @DisplayName("Invalid refresh-token — 401 Unauthorized")
        void refresh_InvalidToken_ShouldReturn401() {
            RefreshRequest request = new RefreshRequest("invalid-token");

            when(refreshTokenService.refreshAccessToken("invalid-token"))
                    .thenReturn(Mono.error(new InvalidTokenException("Invalid refresh token")));

            webTestClient.post()
                    .uri(BASE_URL + "/refresh")
                    .contentType(MediaType.APPLICATION_JSON)
                    .bodyValue(request)
                    .exchange()
                    .expectStatus().isUnauthorized()
                    .expectBody()
                    .jsonPath("$.error").isEqualTo("INVALID_TOKEN");
        }

        @Test
        @DisplayName("Expired refresh-token — 401 Unauthorized")
        void refresh_ExpiredToken_ShouldReturn401() {
            RefreshRequest request = new RefreshRequest("expired-token");

            when(refreshTokenService.refreshAccessToken("expired-token"))
                    .thenReturn(Mono.error(new TokenExpiredException(
                            "Refresh token expired or revoked"
                    )));

            webTestClient.post()
                    .uri(BASE_URL + "/refresh")
                    .contentType(MediaType.APPLICATION_JSON)
                    .bodyValue(request)
                    .exchange()
                    .expectStatus().isUnauthorized()
                    .expectBody()
                    .jsonPath("$.error").isEqualTo("TOKEN_EXPIRED");
        }
    }
}