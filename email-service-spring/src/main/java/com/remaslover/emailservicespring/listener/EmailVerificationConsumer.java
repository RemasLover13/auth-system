package com.remaslover.emailservicespring.listener;

import com.remaslover.emailservicespring.exception.EmailProcessingException;
import com.remaslover.emailservicespring.model.EmailVerificationEvent;
import com.remaslover.emailservicespring.service.EmailSenderService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.support.Acknowledgment;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class EmailVerificationConsumer {

    private final EmailSenderService emailSenderService;

    @KafkaListener(
            topics = "email-verification-request",
            groupId = "${spring.kafka.consumer.group-id}",
            containerFactory = "kafkaListenerContainerFactory"
    )
    public void consume(@Payload EmailVerificationEvent event, Acknowledgment acknowledgment) {
        log.info("Received verification event: requestId={}, email={}",
                event.getRequestId(), event.getEmail());

        emailSenderService.sendVerificationEmail(event)
                .doOnSuccess(unused -> {
                    log.info("Successfully processed event: requestId={}", event.getRequestId());
                    if (acknowledgment != null) {
                        acknowledgment.acknowledge();
                    }
                })
                .doOnError(throwable -> {
                    log.error("Failed to process event: requestId={}, error={}",
                            event.getRequestId(), throwable.getMessage());
                })
                .subscribe(
                        v -> log.debug("Event processed: {}", event.getRequestId()),
                        error -> {
                            log.error("Error consuming event: requestId={}", event.getRequestId(), error);
                            throw new EmailProcessingException("Email processing failed", error);
                        }
                );
    }
}