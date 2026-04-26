package com.remaslover.authservice.service;

public interface VerificationCodeService {

    String generateCode();

    boolean matches(String providedCode, String storedCode);
}
