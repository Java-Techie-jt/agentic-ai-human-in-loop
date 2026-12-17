package com.javatechie.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.regex.Pattern;

@Component
public class SupportCredentials {
    private static final Pattern TOKEN = Pattern.compile("[A-Za-z0-9_-]{32,256}");
    private final byte[] operator;
    private final byte[] approver;

    public SupportCredentials(@Value("${support.operator-token}") String operator,
                              @Value("${support.approver-token}") String approver) {
        if (!TOKEN.matcher(operator).matches() || !TOKEN.matcher(approver).matches()
                || operator.equals(approver)) {
            throw new IllegalArgumentException("Configure distinct, URL-safe support and approver tokens (32–256 characters).");
        }
        this.operator = operator.getBytes(StandardCharsets.UTF_8);
        this.approver = approver.getBytes(StandardCharsets.UTF_8);
    }

    public boolean isOperator(String token) {
        return MessageDigest.isEqual(operator, token.getBytes(StandardCharsets.UTF_8));
    }

    public boolean isApprover(String token) {
        return MessageDigest.isEqual(approver, token.getBytes(StandardCharsets.UTF_8));
    }

    public byte[] signingKey() {
        return approver.clone();
    }
}
