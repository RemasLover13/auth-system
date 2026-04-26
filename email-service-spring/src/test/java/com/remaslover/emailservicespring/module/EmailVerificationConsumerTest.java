package com.remaslover.emailservicespring.module;

import com.remaslover.emailservicespring.listener.EmailVerificationConsumer;
import com.remaslover.emailservicespring.model.EmailVerificationEvent;
import com.remaslover.emailservicespring.service.EmailSenderService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.kafka.support.Acknowledgment;
import reactor.core.publisher.Mono;

import java.time.Instant;
import java.util.UUID;

import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("EmailVerificationConsumer Unit Tests")
class EmailVerificationConsumerTest {

    @Mock
    private EmailSenderService emailSenderService;

    @Mock
    private Acknowledgment acknowledgment;

    @InjectMocks
    private EmailVerificationConsumer consumer;

    @Nested
    @DisplayName("consume()")
    class ConsumeTests {

        @Test
        @DisplayName("Should consume event and acknowledge on success")
        void should_Consume_Event_And_Acknowledge() {
            EmailVerificationEvent event = createValidEvent();
            when(emailSenderService.sendVerificationEmail(event))
                    .thenReturn(Mono.empty());

            consumer.consume(event, acknowledgment);

            verify(emailSenderService).sendVerificationEmail(event);
            verify(acknowledgment, timeout(1000)).acknowledge();
        }

        @Test
        @DisplayName("Should handle null acknowledgment gracefully")
        void should_Handle_Null_Acknowledgment() {
            EmailVerificationEvent event = createValidEvent();
            when(emailSenderService.sendVerificationEmail(event))
                    .thenReturn(Mono.empty());

            consumer.consume(event, null);

            verify(emailSenderService).sendVerificationEmail(event);
            verify(acknowledgment, never()).acknowledge();
        }


        private EmailVerificationEvent createValidEvent() {
            return EmailVerificationEvent.builder()
                    .requestId(UUID.randomUUID().toString())
                    .email("test@example.com")
                    .code("123456")
                    .timestamp(Instant.now())
                    .build();
        }
    }
}