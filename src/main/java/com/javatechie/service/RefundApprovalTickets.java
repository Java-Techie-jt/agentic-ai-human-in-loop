package com.javatechie.service;

import com.javatechie.config.SupportCredentials;
import com.javatechie.model.OrderEntity;
import org.springframework.stereotype.Component;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.time.Clock;
import java.time.Duration;
import java.util.Base64;

@Component
class RefundApprovalTickets {
    private static final Duration VALID_FOR = Duration.ofMinutes(10);
    private final byte[] key;
    private final Clock clock;

    // Package-private overload makes expiry checks deterministic in unit tests.
    @org.springframework.beans.factory.annotation.Autowired
    RefundApprovalTickets(SupportCredentials credentials) {
        this(credentials.signingKey(), Clock.systemUTC());
    }

    RefundApprovalTickets(byte[] key, Clock clock) {
        this.key = key.clone();
        this.clock = clock;
    }

    String issue(OrderEntity order) {
        long expiry = clock.instant().plus(VALID_FOR).getEpochSecond();
        return expiry + "." + Base64.getUrlEncoder().withoutPadding().encodeToString(signature(order, expiry));
    }

    boolean matches(OrderEntity order, String ticket) {
        if (ticket == null || !ticket.matches("[0-9]{1,19}\\.[A-Za-z0-9_-]{43}")) {
            return false;
        }
        String[] parts = ticket.split("\\.", 2);
        try {
            long expiry = Long.parseLong(parts[0]);
            long now = clock.instant().getEpochSecond();
            return expiry > now && expiry <= now + VALID_FOR.toSeconds()
                    && MessageDigest.isEqual(signature(order, expiry), Base64.getUrlDecoder().decode(parts[1]));
        } catch (IllegalArgumentException ignored) {
            return false;
        }
    }

    private byte[] signature(OrderEntity order, long expiry) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(key, "HmacSHA256"));
            String[] fields = {"refund-preview-v1", order.getId().toString(), order.getOrderId(),
                    order.getStatus(), order.getPaymentStatus(),
                    order.getTotalAmount().stripTrailingZeros().toPlainString(), Long.toString(expiry)};
            // Length prefixes make the signed snapshot unambiguous.
            for (String field : fields) {
                byte[] bytes = field.getBytes(StandardCharsets.UTF_8);
                mac.update((bytes.length + ":").getBytes(StandardCharsets.UTF_8));
                mac.update(bytes);
            }
            return mac.doFinal();
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Refund preview signing unavailable", e);
        }
    }
}
