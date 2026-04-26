package com.remaslover.authservice.it.controller;

import com.remaslover.authservice.controller.UserRestController;
import com.remaslover.authservice.model.dto.response.UserInfoResponse;
import com.remaslover.authservice.security.JwtAuthenticationFilter;
import com.remaslover.authservice.security.JwtTokenProvider;
import com.remaslover.authservice.security.SecurityConfig;
import com.remaslover.authservice.service.UserService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.r2dbc.autoconfigure.R2dbcAutoConfiguration;
import org.springframework.boot.security.autoconfigure.ReactiveUserDetailsServiceAutoConfiguration;
import org.springframework.boot.security.autoconfigure.SecurityAutoConfiguration;
import org.springframework.boot.security.autoconfigure.web.reactive.ReactiveWebSecurityAutoConfiguration;
import org.springframework.boot.webflux.test.autoconfigure.WebFluxTest;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.FilterType;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

import java.time.LocalDateTime;
import java.util.UUID;

import static org.assertj.core.api.AssertionsForClassTypes.assertThat;
import static org.mockito.Mockito.when;

@WebFluxTest(
        controllers = UserRestController.class,
        excludeFilters = @ComponentScan.Filter(
                type = FilterType.ASSIGNABLE_TYPE,
                classes = {JwtAuthenticationFilter.class, JwtTokenProvider.class, SecurityConfig.class}
        ),
        excludeAutoConfiguration = {
                R2dbcAutoConfiguration.class,
                ReactiveWebSecurityAutoConfiguration.class,
                ReactiveUserDetailsServiceAutoConfiguration.class,
                SecurityAutoConfiguration.class
        }
)
@Import(UserRestController.class)
class UserRestControllerTest {

    @Autowired
    private UserRestController userRestController;
    @MockitoBean
    private UserService userService;

    private static final UUID USER_ID = UUID.fromString("12345678-1234-1234-1234-123456789abc");
    private static final String EMAIL = "test@example.com";

    @Nested
    @DisplayName("getUserInfoInternal")
    class GetUserInfoInternal {

        @Test
        @DisplayName("Successful getting of user information")
        void should_Return_UserInfo() {
            UserInfoResponse expectedResponse = UserInfoResponse.builder()
                    .id(USER_ID)
                    .email(EMAIL)
                    .verified(true)
                    .createdAt(LocalDateTime.of(2024, 1, 1, 12, 0))
                    .verifiedAt(LocalDateTime.of(2024, 1, 2, 10, 30))
                    .build();

            when(userService.getUserInfo(USER_ID))
                    .thenReturn(Mono.just(expectedResponse));

            StepVerifier.create(userRestController.getUserInfoInternal(USER_ID))
                    .assertNext(response -> {
                        assertThat(response.getId()).isEqualTo(USER_ID);
                        assertThat(response.getEmail()).isEqualTo(EMAIL);
                        assertThat(response.isVerified()).isTrue();
                        assertThat(response.getCreatedAt()).isEqualTo(
                                LocalDateTime.of(2024, 1, 1, 12, 0));
                        assertThat(response.getVerifiedAt()).isEqualTo(
                                LocalDateTime.of(2024, 1, 2, 10, 30));
                    })
                    .verifyComplete();
        }

        @Test
        @DisplayName("User not found - error")
        void should_Throw_Exception_When_UserNotFound() {
            when(userService.getUserInfo(USER_ID))
                    .thenReturn(Mono.error(new RuntimeException("User not found")));

            StepVerifier.create(userRestController.getUserInfoInternal(USER_ID))
                    .expectErrorMatches(throwable ->
                            throwable instanceof RuntimeException &&
                                    throwable.getMessage().equals("User not found"))
                    .verify();
        }

        @Test
        @DisplayName("Unverified User")
        void should_Return_UnverifiedUser() {
            UserInfoResponse expectedResponse = UserInfoResponse.builder()
                    .id(USER_ID)
                    .email(EMAIL)
                    .verified(false)
                    .createdAt(LocalDateTime.of(2024, 3, 15, 9, 0))
                    .verifiedAt(null)
                    .build();

            when(userService.getUserInfo(USER_ID))
                    .thenReturn(Mono.just(expectedResponse));

            StepVerifier.create(userRestController.getUserInfoInternal(USER_ID))
                    .assertNext(response -> {
                        assertThat(response.isVerified()).isFalse();
                        assertThat(response.getVerifiedAt()).isNull();
                    })
                    .verifyComplete();
        }

        @Test
        @DisplayName("get error of db")
        void should_Propagate_DatabaseError() {
            when(userService.getUserInfo(USER_ID))
                    .thenReturn(Mono.error(new RuntimeException("Database connection failed")));

            StepVerifier.create(userRestController.getUserInfoInternal(USER_ID))
                    .expectError(RuntimeException.class)
                    .verify();
        }
    }
}
