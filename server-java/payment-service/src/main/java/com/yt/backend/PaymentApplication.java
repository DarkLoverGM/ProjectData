package com.yt.backend;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.data.mongo.MongoDataAutoConfiguration;
import org.springframework.boot.autoconfigure.data.mongo.MongoRepositoriesAutoConfiguration;
import org.springframework.boot.autoconfigure.mongo.MongoAutoConfiguration;
import org.springframework.boot.autoconfigure.security.servlet.UserDetailsServiceAutoConfiguration;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * payment-service runs 100% on PostgreSQL (`payment_db`) using lightweight Spring JDBC (no MongoDB connection,
 * no Hibernate/JPA Metaspace bloat) to enforce strict Database-per-Service isolation under 200MB RAM.
 */
@SpringBootApplication(exclude = {
        UserDetailsServiceAutoConfiguration.class,
        MongoAutoConfiguration.class,
        MongoDataAutoConfiguration.class,
        MongoRepositoriesAutoConfiguration.class
})
@EnableAsync       // Lab 04: xử lý bất đồng bộ với @Async
@EnableScheduling  // Lab 05: tác vụ định kỳ với @Scheduled
public class PaymentApplication {

    public static void main(String[] args) {
        SpringApplication.run(PaymentApplication.class, args);
    }
}
