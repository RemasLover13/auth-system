package com.remaslover.authservice.service;

import com.remaslover.authservice.model.dto.request.LoginRequest;
import com.remaslover.authservice.model.dto.request.RegisterRequest;
import com.remaslover.authservice.model.dto.request.VerifyRequest;
import com.remaslover.authservice.model.dto.response.AuthResponse;
import reactor.core.publisher.Mono;

public interface AuthService {


    Mono<Void> register(RegisterRequest request);

    Mono<AuthResponse> verify(VerifyRequest request);

    Mono<AuthResponse> login(LoginRequest request);

}
