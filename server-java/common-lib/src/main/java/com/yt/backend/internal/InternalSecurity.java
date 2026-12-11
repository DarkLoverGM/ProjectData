package com.yt.backend.internal;

import com.yt.backend.common.ApiException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

/** Validates the shared secret header for service-to-service /internal/** endpoints. */
@Component
public class InternalSecurity {

    public static final String HEADER = "X-Internal-Secret";

    private final byte[] secretBytes;

    public InternalSecurity(@Value("${app.internal.secret:yt-microservices-internal-secret-2026}") String secret) {
        this.secretBytes = secret.getBytes(StandardCharsets.UTF_8);
    }

    public void verify(String provided) {
        if (provided == null || !MessageDigest.isEqual(secretBytes, provided.getBytes(StandardCharsets.UTF_8))) {
            throw new ApiException(403, "Forbidden internal endpoint");
        }
    }
}
