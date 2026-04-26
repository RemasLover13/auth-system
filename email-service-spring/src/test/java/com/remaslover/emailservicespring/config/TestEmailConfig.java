package com.remaslover.emailservicespring.config;

import com.remaslover.emailservicespring.model.EmailVerificationEvent;
import com.remaslover.emailservicespring.service.EmailSenderService;
import com.remaslover.emailservicespring.service.impl.EmailSenderServiceImpl;
import com.remaslover.emailservicespring.service.impl.NotificationService;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

@TestConfiguration
public class TestEmailConfig {

    /**
     * Хранилище для отслеживания событий в тестах — потокобезопасное
     */
    @Bean
    @Primary
    public TestableNotificationService testNotificationService() { // ← Конкретный тип!
        return new TestableNotificationService();
    }

    /**
     * Реальный сервис, но с детерминированным поведением для тестов
     */
    @Bean
    @Primary
    public EmailSenderService testEmailSenderService(NotificationService notificationService) {
        // Создаём реальный сервис, но переопределяем поля через рефлексию в тесте
        // или используем конструктор, если он есть
        return new EmailSenderServiceImpl(notificationService);
    }

    /**
     * Тестовая обёртка над NotificationService для сбора событий
     */
    public static class TestableNotificationService extends NotificationService {
        private final ConcurrentMap<String, SentEmail> sentEmails = new ConcurrentHashMap<>();
        private final ConcurrentMap<String, FailedEmail> failedEmails = new ConcurrentHashMap<>();

        @Override
        public void logEmailSent(com.remaslover.emailservicespring.model.EmailVerificationEvent event, String content) {
            super.logEmailSent(event, content);
            sentEmails.put(event.getRequestId(), new SentEmail(event, content));
        }

        @Override
        public void logEmailFailure(com.remaslover.emailservicespring.model.EmailVerificationEvent event, String error) {
            super.logEmailFailure(event, error);
            failedEmails.put(event.getRequestId(), new FailedEmail(event, error));
        }

        public boolean wasSent(String requestId) {
            return sentEmails.containsKey(requestId);
        }

        public boolean wasFailed(String requestId) {
            return failedEmails.containsKey(requestId);
        }

        public SentEmail getSent(String requestId) {
            return sentEmails.get(requestId);
        }

        public FailedEmail getFailed(String requestId) {
            return failedEmails.get(requestId);
        }

        public void clear() {
            sentEmails.clear();
            failedEmails.clear();
        }

        public record SentEmail(EmailVerificationEvent event, String content) {}
        public record FailedEmail(EmailVerificationEvent event, String error) {}
    }
}
