package com.remaslover.service;

import com.remaslover.model.EmailVerificationEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class EmailPrinter {

    private static final Logger log = LoggerFactory.getLogger(EmailPrinter.class);

    public void printEmail(EmailVerificationEvent event) {
        String emailContent = buildVerificationEmail(event);

        System.out.println("=".repeat(60));
        System.out.println("NEW EMAIL VERIFICATION REQUEST");
        System.out.println("=".repeat(60));
        System.out.println(emailContent);
        System.out.println("=".repeat(60));
        System.out.println();

        log.info("Email verification printed for: {}", event.getEmail());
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