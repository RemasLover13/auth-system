package com.remaslover.authservice.handler;

import com.remaslover.authservice.handler.exception.*;
import com.remaslover.authservice.model.dto.response.ErrorResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.bind.support.WebExchangeBindException;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.time.LocalDateTime;
import java.util.stream.Collectors;

@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(EmailAlreadyExistsException.class)
    @ResponseStatus(HttpStatus.CONFLICT)
    public Mono<ErrorResponse> handleEmailAlreadyExists(EmailAlreadyExistsException ex,
                                                        ServerWebExchange exchange) {
        log.warn("Email conflict: {}", ex.getMessage());
        return buildErrorResponse("EMAIL_CONFLICT", ex.getMessage(), HttpStatus.CONFLICT, exchange);
    }

    @ExceptionHandler(UserNotFoundException.class)
    @ResponseStatus(HttpStatus.NOT_FOUND)
    public Mono<ErrorResponse> handleUserNotFound(UserNotFoundException ex,
                                                  ServerWebExchange exchange) {
        log.warn("User not found: {}", ex.getMessage());
        return buildErrorResponse("USER_NOT_FOUND", ex.getMessage(), HttpStatus.NOT_FOUND, exchange);
    }

    @ExceptionHandler(InvalidTokenException.class)
    @ResponseStatus(HttpStatus.UNAUTHORIZED)
    public Mono<ErrorResponse> handleInvalidToken(InvalidTokenException ex,
                                                  ServerWebExchange exchange) {
        log.warn("Invalid token: {}", ex.getMessage());
        return buildErrorResponse("INVALID_TOKEN", ex.getMessage(), HttpStatus.UNAUTHORIZED, exchange);
    }

    @ExceptionHandler(TokenExpiredException.class)
    @ResponseStatus(HttpStatus.UNAUTHORIZED)
    public Mono<ErrorResponse> handleTokenExpired(TokenExpiredException ex,
                                                  ServerWebExchange exchange) {
        log.warn("Token expired: {}", ex.getMessage());
        return buildErrorResponse("TOKEN_EXPIRED", ex.getMessage(), HttpStatus.UNAUTHORIZED, exchange);
    }

    @ExceptionHandler(VerificationCodeException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public Mono<ErrorResponse> handleVerificationCode(VerificationCodeException ex,
                                                      ServerWebExchange exchange) {
        log.warn("Verification error: {}", ex.getMessage());
        return buildErrorResponse("VERIFICATION_ERROR", ex.getMessage(), HttpStatus.BAD_REQUEST, exchange);
    }

    @ExceptionHandler(SecurityException.class)
    @ResponseStatus(HttpStatus.UNAUTHORIZED)
    public Mono<ErrorResponse> handleSecurityException(SecurityException ex,
                                                       ServerWebExchange exchange) {
        log.error("Security error: {}", ex.getMessage());
        return buildErrorResponse("UNAUTHORIZED", "Authentication failed",
                HttpStatus.UNAUTHORIZED, exchange);
    }

    @ExceptionHandler(ResponseStatusException.class)
    public Mono<ErrorResponse> handleResponseStatusException(ResponseStatusException ex,
                                                             ServerWebExchange exchange) {
        log.error("Response status error: {}", ex.getMessage());
        HttpStatus status = HttpStatus.valueOf(ex.getStatusCode().value());
        return buildErrorResponse(status.name(), ex.getReason(), status, exchange);
    }

    @ExceptionHandler(WebExchangeBindException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public Mono<ErrorResponse> handleValidationException(WebExchangeBindException ex,
                                                         ServerWebExchange exchange) {
        String errors = ex.getBindingResult().getFieldErrors().stream()
                .map(error -> error.getField() + ": " + error.getDefaultMessage())
                .collect(Collectors.joining(", "));

        log.warn("Validation error: {}", errors);
        return buildErrorResponse("VALIDATION_ERROR", "Validation failed: " + errors,
                HttpStatus.BAD_REQUEST, exchange);
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    @ResponseStatus(HttpStatus.CONFLICT)
    public Mono<ErrorResponse> handleDataIntegrityViolation(DataIntegrityViolationException ex,
                                                            ServerWebExchange exchange) {
        log.error("Data integrity violation: {}", ex.getMessage());
        return buildErrorResponse("DATA_CONFLICT", "Operation violates data integrity",
                HttpStatus.CONFLICT, exchange);
    }

    @ExceptionHandler(RuntimeException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public Mono<ErrorResponse> handleRuntimeException(RuntimeException ex,
                                                      ServerWebExchange exchange) {
        log.error("Runtime error: {}", ex.getMessage(), ex);
        return buildErrorResponse("BAD_REQUEST", ex.getMessage(), HttpStatus.BAD_REQUEST, exchange);
    }

    @ExceptionHandler(Exception.class)
    @ResponseStatus(HttpStatus.INTERNAL_SERVER_ERROR)
    public Mono<ErrorResponse> handleGenericException(Exception ex,
                                                      ServerWebExchange exchange) {
        log.error("Unhandled exception: {}", ex.getMessage(), ex);
        return buildErrorResponse("INTERNAL_ERROR", "An unexpected error occurred",
                HttpStatus.INTERNAL_SERVER_ERROR, exchange);
    }

    private Mono<ErrorResponse> buildErrorResponse(String error, String message,
                                                   HttpStatus status,
                                                   ServerWebExchange exchange) {
        return Mono.just(ErrorResponse.builder()
                .error(error)
                .message(message)
                .status(status.value())
                .timestamp(LocalDateTime.now())
                .path(exchange.getRequest().getURI().getPath())
                .build());
    }
}