package com.yt.backend.internal;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.lang.management.ManagementFactory;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Lightweight health & memory metrics endpoint for Docker healthchecks and cluster monitoring.
 * Avoids Spring Boot Actuator + Micrometer memory overhead (~20MB saved per service).
 */
@RestController
public class HealthController {

    private final String serviceName;
    private final int port;
    private final String dbInfo;

    public HealthController(
            @Value("${spring.application.name:yt-service}") String serviceName,
            @Value("${server.port:8080}") int port,
            @Value("${app.db.info:MongoDB}") String dbInfo) {
        this.serviceName = serviceName;
        this.port = port;
        this.dbInfo = dbInfo;
    }

    @GetMapping("/health")
    public Map<String, Object> health() {
        Runtime rt = Runtime.getRuntime();
        long heapUsed = rt.totalMemory() - rt.freeMemory();
        long heapMax = rt.maxMemory();
        Map<String, Object> res = new LinkedHashMap<>();
        res.put("status", "UP");
        res.put("service", serviceName);
        res.put("port", port);
        res.put("database", dbInfo);
        res.put("uptimeSeconds", ManagementFactory.getRuntimeMXBean().getUptime() / 1000);
        res.put("heapUsedMB", Math.round(heapUsed / (1024.0 * 1024.0) * 10.0) / 10.0);
        res.put("heapMaxMB", Math.round(heapMax / (1024.0 * 1024.0) * 10.0) / 10.0);
        res.put("javaVersion", System.getProperty("java.version"));
        return res;
    }
}
