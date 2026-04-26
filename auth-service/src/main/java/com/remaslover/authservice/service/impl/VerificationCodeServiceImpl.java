package com.remaslover.authservice.service.impl;

import com.remaslover.authservice.service.VerificationCodeService;
import org.springframework.stereotype.Service;

import java.security.SecureRandom;

@Service
public class VerificationCodeServiceImpl implements VerificationCodeService {
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();
    private static final int CODE_LENGTH = 6;


    @Override
    public String generateCode() {
        int code = 100000 + SECURE_RANDOM.nextInt(900000);
        return String.valueOf(code);
    }


    @Override
    public boolean matches(String providedCode, String storedCode) {
        if (providedCode == null || storedCode == null) {
            return false;
        }
        return providedCode.equals(storedCode);
    }
}
