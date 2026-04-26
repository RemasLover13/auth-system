package com.remaslover.emailservicespring.listener;

import com.remaslover.emailservicespring.model.EmailVerificationEvent;
import com.remaslover.emailservicespring.service.impl.NotificationService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;


@Slf4j
@Component
@RequiredArgsConstructor
public class DeadLetterConsumer {

    private final NotificationService notificationService;

    @KafkaListener(
            topics = "email-verification-request.DLT",
            groupId = "${spring.kafka.consumer.group-id}-dlt"
    )
    public void handleDeadLetter(EmailVerificationEvent event) {
        log.error("""
                ============================================
                DEAD LETTER - Max retries exceeded
                ============================================
                Request ID: {}
                Email: {}
                Original Timestamp: {}
                --------------------------------------------
                This message will not be retried automatically.
                Manual intervention may be required.
                ============================================
                """,
                event.getRequestId(),
                event.getEmail(),
                event.getTimestamp()
        );

        notificationService.logEmailFailure(event, "Max retries exceeded, moved to DLT");
    }
}
