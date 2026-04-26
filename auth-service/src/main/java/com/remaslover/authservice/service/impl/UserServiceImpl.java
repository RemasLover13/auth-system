package com.remaslover.authservice.service.impl;

import com.remaslover.authservice.model.dto.response.UserInfoResponse;
import com.remaslover.authservice.repository.UserRepository;
import com.remaslover.authservice.service.UserService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class UserServiceImpl implements UserService {

    private final UserRepository userRepository;

    @Override
    public Mono<UserInfoResponse> getUserInfo(UUID userId) {
        return userRepository.findById(userId)
                .switchIfEmpty(Mono.error(new RuntimeException("User not found")))
                .map(user -> UserInfoResponse.builder()
                        .id(user.getId())
                        .email(user.getEmail())
                        .verified(user.isVerified())
                        .createdAt(user.getCreatedAt())
                        .verifiedAt(user.getVerifiedAt())
                        .build());
    }
}