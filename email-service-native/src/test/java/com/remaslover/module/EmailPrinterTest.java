package com.remaslover.module;

import com.remaslover.model.EmailVerificationEvent;
import com.remaslover.service.EmailPrinter;
import org.junit.jupiter.api.*;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("EmailPrinter Unit Tests")
class EmailPrinterTest {

    private EmailPrinter emailPrinter;
    private final PrintStream originalOut = System.out;
    private ByteArrayOutputStream testOut;

    @BeforeEach
    void setUp() {
        testOut = new ByteArrayOutputStream();
        System.setOut(new PrintStream(testOut));
        emailPrinter = new EmailPrinter();
    }

    @AfterEach
    void tearDown() {
        System.setOut(originalOut);
    }

    @Nested
    @DisplayName("printEmail()")
    class PrintEmailTests {

        @Test
        @DisplayName("Should print formatted email with all fields")
        void should_Print_Formatted_Email() {
            EmailVerificationEvent event = createValidEvent();

            emailPrinter.printEmail(event);

            String output = testOut.toString();
            assertThat(output)
                    .contains("NEW EMAIL VERIFICATION REQUEST")
                    .contains("To: " + event.getEmail())
                    .contains("Your verification code is: " + event.getCode())
                    .contains("Request ID: " + event.getRequestId())
                    .contains("Timestamp: " + event.getTimestamp().toString());
        }

        @Test
        @DisplayName("Should contain email address")
        void should_Contain_Email_Address() {
            String testEmail = "user@example.com";
            EmailVerificationEvent event = EmailVerificationEvent.builder()
                    .email(testEmail)
                    .code("123456")
                    .requestId(UUID.randomUUID().toString())
                    .timestamp(Instant.now())
                    .build();

            emailPrinter.printEmail(event);

            assertThat(testOut.toString()).contains(testEmail);
        }

        @Test
        @DisplayName("Should contain verification code")
        void should_Contain_Verification_Code() {
            String testCode = "987654";
            EmailVerificationEvent event = EmailVerificationEvent.builder()
                    .email("test@example.com")
                    .code(testCode)
                    .requestId(UUID.randomUUID().toString())
                    .timestamp(Instant.now())
                    .build();

            emailPrinter.printEmail(event);

            assertThat(testOut.toString()).contains(testCode);
        }

        @Test
        @DisplayName("Should handle null fields gracefully")
        void should_Handle_Null_Fields() {
            EmailVerificationEvent event = EmailVerificationEvent.builder()
                    .email("test@example.com")
                    .code("123456")
                    .requestId(null)
                    .timestamp(null)
                    .build();

            emailPrinter.printEmail(event);

            String output = testOut.toString();
            assertThat(output)
                    .contains("test@example.com")
                    .contains("123456")
                    .contains("null");
        }

        @Test
        @DisplayName("Should contain expiry information")
        void should_Contain_Expiry_Info() {
            EmailVerificationEvent event = createValidEvent();

            emailPrinter.printEmail(event);

            assertThat(testOut.toString())
                    .contains("This code will expire in 15 minutes");
        }

        @Test
        @DisplayName("Should print separator lines")
        void should_Print_Separator_Lines() {
            EmailVerificationEvent event = createValidEvent();
            String separator = "=".repeat(60);

            emailPrinter.printEmail(event);

            String output = testOut.toString();
            assertThat(output).contains(separator);
        }
    }

    private EmailVerificationEvent createValidEvent() {
        return EmailVerificationEvent.builder()
                .email("test@example.com")
                .code("123456")
                .timestamp(Instant.now())
                .requestId(UUID.randomUUID().toString())
                .build();
    }
}
