package com.remaslover.emailservicespring.module;

import com.remaslover.emailservicespring.model.EmailVerificationEvent;
import com.remaslover.emailservicespring.service.impl.EmailSenderServiceImpl;
import com.remaslover.emailservicespring.service.impl.NotificationService;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("EmailSenderServiceImpl Unit Tests")
class EmailSenderServiceImplTest {

    @Mock
    private NotificationService notificationService;

    @InjectMocks
    private EmailSenderServiceImpl emailSenderService;

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(emailSenderService, "successRate", 1.0);
        ReflectionTestUtils.setField(emailSenderService, "maxDelayMs", 10L);
    }

    @Nested
    @DisplayName("sendVerificationEmail()")
    class SendVerificationEmailTests {

        @Test
        @DisplayName("Should send verification email successfully")
        void should_Send_Verification_Email_Successfully() {
            EmailVerificationEvent event = createValidEvent();

            Mono<Void> result = emailSenderService.sendVerificationEmail(event);

            StepVerifier.create(result)
                    .verifyComplete();

            verify(notificationService).logEmailSent(eq(event), any(String.class));
        }

        @Test
        @DisplayName("Should generate correct email content")
        void should_Generate_Correct_Email_Content() {
            EmailVerificationEvent event = EmailVerificationEvent.builder()
                    .requestId(UUID.randomUUID().toString())
                    .email("test@example.com")
                    .code("123456")
                    .timestamp(Instant.now())
                    .build();

            Mono<Void> result = emailSenderService.sendVerificationEmail(event);

            StepVerifier.create(result)
                    .verifyComplete();

            verify(notificationService).logEmailSent(
                    eq(event),
                    argThat(content ->
                            content.contains(event.getEmail()) &&
                                    content.contains(event.getCode()) &&
                                    content.contains("Your Verification Code")
                    )
            );
        }

        @Test
        @DisplayName("Should handle exception when success rate is 0")
        void should_Handle_Exception_When_Failure_Simulated() {
            ReflectionTestUtils.setField(emailSenderService, "successRate", 0.0);
            EmailVerificationEvent event = createValidEvent();

            Mono<Void> result = emailSenderService.sendVerificationEmail(event);

            StepVerifier.create(result)
                    .expectError(RuntimeException.class)
                    .verify();

            verify(notificationService, never()).logEmailSent(any(), any());
        }

        @Test
        @DisplayName("Should handle multiple events independently")
        void should_Handle_Multiple_Events_Independently() {
            EmailVerificationEvent event1 = createValidEvent();
            EmailVerificationEvent event2 = createValidEvent();
            EmailVerificationEvent event3 = createValidEvent();

            Mono<Void> result1 = emailSenderService.sendVerificationEmail(event1);
            Mono<Void> result2 = emailSenderService.sendVerificationEmail(event2);
            Mono<Void> result3 = emailSenderService.sendVerificationEmail(event3);

            StepVerifier.create(Mono.when(result1, result2, result3))
                    .verifyComplete();

            verify(notificationService, times(3)).logEmailSent(any(), any());
        }
    }

    @Nested
    @DisplayName("isEmailServiceAvailable()")
    class IsEmailServiceAvailableTests {

        @Test
        @DisplayName("Should return service availability status")
        void should_Return_Service_Availability() {
            Mono<Boolean> result = emailSenderService.isEmailServiceAvailable();

            StepVerifier.create(result)
                    .assertNext(available -> {
                        assertThat(available).isInstanceOf(Boolean.class);
                    })
                    .verifyComplete();
        }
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