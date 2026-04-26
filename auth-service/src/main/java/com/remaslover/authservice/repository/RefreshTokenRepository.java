package com.remaslover.authservice.repository;

import com.remaslover.authservice.model.entity.RefreshToken;
import org.springframework.data.r2dbc.repository.Query;
import org.springframework.data.r2dbc.repository.R2dbcRepository;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Mono;

import java.util.UUID;

@Repository
public interface RefreshTokenRepository extends R2dbcRepository<RefreshToken, UUID> {


    Mono<RefreshToken> findByToken(String token);


    @Query("WITH updated AS (" +
            "  UPDATE refresh_tokens " +
            "  SET revoked = true, updated_at = NOW() " +
            "  WHERE user_id = :userId AND revoked = false " +
            "  RETURNING id" +
            ") SELECT COUNT(*) FROM updated")
    Mono<Integer> revokeAllUserTokens(UUID userId);


}
