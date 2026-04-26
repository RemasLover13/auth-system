package com.remaslover.authservice.security;

import lombok.AllArgsConstructor;
import lombok.Data;

import java.util.UUID;


@Data
@AllArgsConstructor
public class JwtPrincipal {
    private UUID userId;
    private String email;
    private boolean verified;
}
