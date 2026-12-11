package com.yt.backend.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import org.springframework.web.filter.CorsFilter;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Shared CORS configuration across all microservices.
 * Runs at highest precedence so 429 / 503 responses still include CORS headers.
 */
@Configuration
public class CorsConfig {

    public static final List<String> DEFAULT_ORIGINS = List.of(
            "http://localhost:3000",
            "http://localhost:3001",
            "http://127.0.0.1:3000",
            "http://127.0.0.1:3001",
            "http://192.168.100.122:3000",
            "http://192.168.1.7:3000",
            "http://192.168.100.122:8081"
    );

    public static List<String> resolveOrigins(String extraOrigins, String clientUrl, String serverUrl) {
        List<String> origins = new ArrayList<>(DEFAULT_ORIGINS);
        if (extraOrigins != null && !extraOrigins.isBlank()) {
            Arrays.stream(extraOrigins.split(","))
                    .map(String::trim)
                    .filter(s -> !s.isEmpty())
                    .forEach(origins::add);
        }
        if (clientUrl != null && !clientUrl.isBlank()) origins.add(clientUrl.trim());
        if (serverUrl != null && !serverUrl.isBlank()) origins.add(serverUrl.trim());
        return origins.stream().distinct().toList();
    }

    @Bean
    public FilterRegistrationBean<CorsFilter> corsFilter(
            @Value("${app.cors.allowed-origins:}") String extraOrigins,
            @Value("${app.client-url:http://localhost:3000}") String clientUrl,
            @Value("${app.server-url:http://localhost:3001}") String serverUrl) {
        CorsConfiguration config = new CorsConfiguration();
        config.setAllowedOrigins(resolveOrigins(extraOrigins, clientUrl, serverUrl));
        config.setAllowedMethods(List.of("GET", "HEAD", "PUT", "PATCH", "POST", "DELETE", "OPTIONS"));
        config.setAllowedHeaders(List.of("*"));
        config.setAllowCredentials(true);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", config);

        FilterRegistrationBean<CorsFilter> bean = new FilterRegistrationBean<>(new CorsFilter(source));
        bean.setOrder(Ordered.HIGHEST_PRECEDENCE);
        return bean;
    }
}
