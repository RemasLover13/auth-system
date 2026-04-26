package com.remaslover.authservice.service;

import com.remaslover.authservice.model.dto.response.UserInfoResponse;
import reactor.core.publisher.Mono;

import java.util.UUID;

public interface UserService {
    Mono<UserInfoResponse> getUserInfo(UUID userId);
}