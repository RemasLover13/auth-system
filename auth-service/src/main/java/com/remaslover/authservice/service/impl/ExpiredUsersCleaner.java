package com.remaslover.authservice.service.impl;

import com.remaslover.authservice.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@EnableScheduling
@RequiredArgsConstructor
public class ExpiredUsersCleaner {

    private final UserRepository userRepository;

    @EventListener(ApplicationReadyEvent.class)
    @Scheduled(cron = "0 0 * * * *")
    public void cleanExpiredUsers() {
        log.info("Starting cleanup of expired unverified users");

        userRepository.findExpiredUnverifiedUsers()
                .flatMap(userRepository::delete)
                .collectList()
                .subscribe(deleted -> log.info("Cleaned up {} expired users", deleted.size()));
    }
}