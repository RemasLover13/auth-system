package com.remaslover.emailservicespring.service.impl;

import com.remaslover.emailservicespring.model.EmailVerificationEvent;
import org.springframework.stereotype.Service;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
public class NotificationService {

    public void logEmailSent(EmailVerificationEvent event, String content) {
        log.info("""
                ============================================
                 EMAIL SENT
                ============================================
                Request ID: {}
                To: {}
                Code: {}
                Timestamp: {}
                --------------------------------------------
                Content Preview:
                {}
                ============================================
                """,
                event.getRequestId(),
                event.getEmail(),
                event.getCode(),
                event.getTimestamp(),
                content.lines().limit(5).reduce("", (a, b) -> a + "\n" + b)
        );
    }

    public void logEmailFailure(EmailVerificationEvent event, String error) {
        log.error("""
                ============================================
                 EMAIL FAILED
                ============================================
                Request ID: {}
                To: {}
                Error: {}
                ============================================
                """,
                event.getRequestId(),
                event.getEmail(),
                error
        );
    }
}