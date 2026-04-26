package com.remaslover.emailservicespring.module;

import com.remaslover.emailservicespring.listener.DeadLetterConsumer;
import com.remaslover.emailservicespring.model.EmailVerificationEvent;
import com.remaslover.emailservicespring.service.impl.NotificationService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
@DisplayName("DeadLetterConsumer Unit Tests")
class DeadLetterConsumerTest {

    @Mock
    private NotificationService notificationService;

    @InjectMocks
    private DeadLetterConsumer consumer;

    @Nested
    @DisplayName("handleDeadLetter()")
    class HandleDeadLetterTests {

        @Test
        @DisplayName("Should log dead letter event")
        void should_Log_Dead_Letter_Event() {
            EmailVerificationEvent event = EmailVerificationEvent.builder()
                    .requestId(UUID.randomUUID().toString())
                    .email("failed@example.com")
                    .code("EXPIRED")
                    .timestamp(Instant.now())
                    .build();

            consumer.handleDeadLetter(event);

            verify(notificationService).logEmailFailure(
                    eq(event),
                    contains("Max retries exceeded")
            );
        }

        @Test
        @DisplayName("Should handle multiple dead letters")
        void should_Handle_Multiple_Dead_Letters() {
            EmailVerificationEvent event1 = EmailVerificationEvent.builder()
                    .requestId(UUID.randomUUID().toString())
                    .email("failed1@example.com")
                    .code("FAIL1")
                    .timestamp(Instant.now())
                    .build();

            EmailVerificationEvent event2 = EmailVerificationEvent.builder()
                    .requestId(UUID.randomUUID().toString())
                    .email("failed2@example.com")
                    .code("FAIL2")
                    .timestamp(Instant.now())
                    .build();

            consumer.handleDeadLetter(event1);
            consumer.handleDeadLetter(event2);

            verify(notificationService, times(2))
                    .logEmailFailure(any(), anyString());
        }
    }
}