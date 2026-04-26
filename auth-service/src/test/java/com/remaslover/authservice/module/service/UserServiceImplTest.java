package com.remaslover.authservice.module.service;

import com.remaslover.authservice.model.entity.User;
import com.remaslover.authservice.repository.UserRepository;
import com.remaslover.authservice.service.impl.UserServiceImpl;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

import java.time.LocalDateTime;
import java.util.UUID;

import static org.assertj.core.api.AssertionsForClassTypes.assertThat;
import static org.mockito.Mockito.when;


@ExtendWith(MockitoExtension.class)
class UserServiceImplTest {

    @Mock
    private UserRepository userRepository;

    @InjectMocks
    private UserServiceImpl userService;

    @Test
    void getUserInfo_ExistingUser_ReturnsUserInfo() {
        UUID userId = UUID.randomUUID();
        User user = User.builder()
                .id(userId)
                .email("test@example.com")
                .verified(true)
                .verifiedAt(LocalDateTime.now())
                .build();

        when(userRepository.findById(userId)).thenReturn(Mono.just(user));

        StepVerifier.create(userService.getUserInfo(userId))
                .assertNext(response -> {
                    assertThat(response.getId()).isEqualTo(userId);
                    assertThat(response.getEmail()).isEqualTo("test@example.com");
                    assertThat(response.isVerified()).isTrue();
                })
                .verifyComplete();
    }

    @Test
    void getUserInfo_NonExistingUser_ThrowsException() {
        UUID userId = UUID.randomUUID();
        when(userRepository.findById(userId)).thenReturn(Mono.empty());

        StepVerifier.create(userService.getUserInfo(userId))
                .expectError(RuntimeException.class)
                .verify();
    }
}