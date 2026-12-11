package com.yt.backend.internal;

import com.yt.backend.auth.BanList;
import org.springframework.web.bind.annotation.*;

import java.util.Date;
import java.util.Map;

/** Receives ban/unban sync pushes from admin-service so every microservice's BanList stays fresh. */
@RestController
@RequestMapping("/internal")
public class InternalBanSyncController {

    private final BanList banList;
    private final InternalSecurity security;

    public InternalBanSyncController(BanList banList, InternalSecurity security) {
        this.banList = banList;
        this.security = security;
    }

    public record BanSyncPayload(String userId, Long untilEpochMs) {}

    @PostMapping("/ban-sync")
    public Map<String, Object> syncBan(
            @RequestHeader(value = InternalSecurity.HEADER, required = false) String secret,
            @RequestBody BanSyncPayload body) {
        security.verify(secret);
        if (body.userId() != null) {
            if (body.untilEpochMs() != null && body.untilEpochMs() > System.currentTimeMillis()) {
                banList.set(body.userId(), new Date(body.untilEpochMs()));
            } else {
                banList.clear(body.userId());
            }
        }
        return Map.of("ok", true);
    }
}
