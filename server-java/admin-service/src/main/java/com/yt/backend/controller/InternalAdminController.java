package com.yt.backend.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.yt.backend.internal.InternalSecurity;
import com.yt.backend.websocket.AdminRealtime;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/** Receives real-time admin events pushed from auth-user-service, video-service, and live-service. */
@RestController
@RequestMapping("/internal/admin")
public class InternalAdminController {

    private final AdminRealtime adminRealtime;
    private final InternalSecurity security;

    public InternalAdminController(AdminRealtime adminRealtime, InternalSecurity security) {
        this.adminRealtime = adminRealtime;
        this.security = security;
    }

    @PostMapping("/event")
    public Map<String, Object> publishEvent(@RequestHeader(value = InternalSecurity.HEADER, required = false) String secret,
                                            @RequestBody JsonNode event) {
        security.verify(secret);
        if (event != null) {
            adminRealtime.publishRaw(event);
        }
        return Map.of("ok", true);
    }
}
