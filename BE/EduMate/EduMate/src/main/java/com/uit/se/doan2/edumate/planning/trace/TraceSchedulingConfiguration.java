package com.uit.se.doan2.edumate.planning.trace;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;

@Configuration
class TraceSchedulingConfiguration {
    @Bean("taskScheduler")
    ThreadPoolTaskScheduler taskScheduler() {
        ThreadPoolTaskScheduler scheduler = new ThreadPoolTaskScheduler();
        scheduler.setPoolSize(1);
        scheduler.setThreadNamePrefix("planning-scheduler-");
        return scheduler;
    }

    @Bean("traceExpiryScheduler")
    ThreadPoolTaskScheduler traceExpiryScheduler() {
        ThreadPoolTaskScheduler scheduler = new ThreadPoolTaskScheduler();
        scheduler.setPoolSize(1);
        scheduler.setThreadNamePrefix("trace-expiry-");
        return scheduler;
    }

    @Bean("planningDeadlineScheduler")
    ThreadPoolTaskScheduler planningDeadlineScheduler() {
        ThreadPoolTaskScheduler scheduler = new ThreadPoolTaskScheduler();
        scheduler.setPoolSize(1);
        scheduler.setThreadNamePrefix("planning-deadline-");
        return scheduler;
    }
}
