package com.remaslover.authservice.repository;

import com.remaslover.authservice.model.entity.User;
import org.springframework.data.r2dbc.repository.Query;
import org.springframework.data.r2dbc.repository.R2dbcRepository;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.util.UUID;

@Repository
public interface UserRepository extends R2dbcRepository<User, UUID> {


    Mono<User> findByEmail(String email);


    @Query("SELECT * FROM users " +
            "WHERE verified = false " +
            "AND code_expiry < NOW()")
    Flux<User> findExpiredUnverifiedUsers();
}
