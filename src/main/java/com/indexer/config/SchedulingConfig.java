package com.indexer.config;

import net.javacrumbs.shedlock.core.LockProvider;
import net.javacrumbs.shedlock.provider.jdbctemplate.JdbcTemplateLockProvider;
import net.javacrumbs.shedlock.spring.annotation.EnableSchedulerLock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.EnableScheduling;

import javax.sql.DataSource;

/**
 * Scheduling configuration with distributed locking via ShedLock.
 *
 * With multiple k8s replicas, @Scheduled tasks fire on every pod simultaneously.
 * ShedLock uses the Oracle shedlock table as a distributed mutex so only ONE
 * replica executes each task per cycle. The others skip and retry next cycle.
 *
 * Kafka @KafkaListener consumers are NOT affected — Kafka's consumer group
 * protocol already distributes partition assignment across replicas correctly.
 */
@Configuration
@EnableScheduling
@EnableSchedulerLock(defaultLockAtMostFor = "30s")
public class SchedulingConfig {

    @Bean
    public LockProvider lockProvider(DataSource dataSource) {
        return new JdbcTemplateLockProvider(
            JdbcTemplateLockProvider.Configuration.builder()
                .withJdbcTemplate(new JdbcTemplate(dataSource))
                .usingDbTime()   // use Oracle SYSTIMESTAMP — avoids clock skew between pods
                .build()
        );
    }
}
