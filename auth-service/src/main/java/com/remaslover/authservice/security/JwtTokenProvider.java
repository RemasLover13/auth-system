package com.remaslover.authservice.security;

import com.remaslover.authservice.handler.exception.InvalidTokenException;
import com.remaslover.authservice.handler.exception.TokenExpiredException;
import com.remaslover.authservice.model.entity.User;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.MalformedJwtException;
import io.jsonwebtoken.security.Keys;
import io.jsonwebtoken.security.SignatureException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.UUID;


@Slf4j
@Component
public class JwtTokenProvider {

    @Value("${jwt.secret}")
    private String secret;

    @Value("${jwt.access-token-ttl:3600}")
    private long accessTokenTtl;

    @Value("${jwt.refresh-token-ttl:604800}")
    private long refreshTokenTtl;


    public String generateAccessToken(User user) {
        Instant now = Instant.now();
        Instant expiry = now.plusSeconds(accessTokenTtl);

        return Jwts.builder()
                .subject(user.getId().toString())
                .claim("email", user.getEmail())
                .claim("verified", user.isVerified())
                .issuedAt(Date.from(now))
                .expiration(Date.from(expiry))
                .id(UUID.randomUUID().toString())
                .signWith(getSigningKey())
                .compact();
    }


    public Mono<Claims> validateToken(String token) {
        try {
            Claims claims = Jwts.parser()
                    .verifyWith(getSigningKey())
                    .build()
                    .parseSignedClaims(token)
                    .getPayload();

            if (claims.getExpiration().before(new Date())) {
                throw new ExpiredJwtException(null, claims, "Token expired");
            }

            return Mono.just(claims);

        } catch (ExpiredJwtException e) {
            log.warn("JWT expired: {}", e.getMessage());
            return Mono.error(new TokenExpiredException("Token expired"));
        } catch (SignatureException e) {
            log.warn("Invalid JWT signature: {}", e.getMessage());
            return Mono.error(new InvalidTokenException("Invalid token signature"));
        } catch (MalformedJwtException e) {
            log.warn("Malformed JWT: {}", e.getMessage());
            return Mono.error(new MalformedJwtException("Malformed token"));
        } catch (Exception e) {
            log.error("JWT validation error", e);
            return Mono.error(new InvalidTokenException("Invalid token"));
        }
    }


    private SecretKey getSigningKey() {
        byte[] keyBytes = secret.getBytes(StandardCharsets.UTF_8);
        return Keys.hmacShaKeyFor(keyBytes);
    }


    public Mono<UUID> getUserIdFromToken(String token) {
        return validateToken(token)
                .map(claims -> UUID.fromString(claims.getSubject()));
    }
}
