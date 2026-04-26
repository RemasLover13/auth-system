package com.remaslover.emailservicespring.service.impl;


import com.remaslover.emailservicespring.model.EmailVerificationEvent;
import com.remaslover.emailservicespring.service.EmailSenderService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

import java.util.Random;

@Slf4j
@Service
@RequiredArgsConstructor
public class EmailSenderServiceImpl implements EmailSenderService {

    @Value("${email.simulation.success-rate}")
    private double successRate;

    @Value("${email.simulation.max-delay-ms}")
    private long maxDelayMs;

    private final Random random = new Random();
    private final NotificationService notificationService;

    @Override
    public Mono<Void> sendVerificationEmail(EmailVerificationEvent event) {
        return Mono.fromRunnable(() -> {
            simulateDelay();

            if (!shouldSucceed()) {
                throw new RuntimeException("Simulated email sending failure");
            }

            String emailContent = buildVerificationEmail(event);
            notificationService.logEmailSent(event, emailContent);

            log.info("Verification email sent successfully: to={}, code={}, requestId={}",
                    event.getEmail(), event.getCode(), event.getRequestId());
        });
    }

    @Override
    public Mono<Boolean> isEmailServiceAvailable() {
        return Mono.just(random.nextDouble() < 0.98);
    }

    private void simulateDelay() {
        try {
            long delay = (long) (random.nextDouble() * maxDelayMs);
            Thread.sleep(delay);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new RuntimeException("Email sending interrupted", e);
        }
    }

    private boolean shouldSucceed() {
        return random.nextDouble() < successRate;
    }

    private String buildVerificationEmail(EmailVerificationEvent event) {
        return String.format("""
                To: %s
                Subject: Your Verification Code
                
                Hello!
                
                Your verification code is: %s
                
                This code will expire in 15 minutes.
                
                If you didn't request this code, please ignore this email.
                
                Best regards,
                Auth Service Team
                
                Request ID: %s
                Timestamp: %s
                """,
                event.getEmail(),
                event.getCode(),
                event.getRequestId(),
                event.getTimestamp()
        );
    }
}
