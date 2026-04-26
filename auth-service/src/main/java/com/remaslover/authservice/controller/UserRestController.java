package com.remaslover.authservice.controller;

import com.remaslover.authservice.model.dto.response.UserInfoResponse;
import com.remaslover.authservice.security.JwtPrincipal;
import com.remaslover.authservice.service.UserService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Mono;

import java.util.UUID;


@Slf4j
@RestController
@RequestMapping("/v1/user")
@RequiredArgsConstructor
public class UserRestController {

    private final UserService userService;


    @GetMapping("/me")
    public Mono<UserInfoResponse> getCurrentUser(
            @AuthenticationPrincipal JwtPrincipal principal
    ) {
        log.debug("Get user info for: {}", principal.getEmail());

        return userService.getUserInfo(principal.getUserId());
    }

    public Mono<UserInfoResponse> getUserInfoInternal(UUID userId) {
        log.debug("Get user info for userId: {}", userId);
        return userService.getUserInfo(userId);
    }
}
