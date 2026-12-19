package com.runloyal.booking.config;

import com.runloyal.common.concurrency.ThreadPoolFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

/**
 * Isolated, bounded, context-propagating thread pools for production multithreading.
 */
@Configuration
public class ConcurrencyConfig {

    @Bean(name = "availabilityIoExecutor")
    public ThreadPoolTaskExecutor availabilityIoExecutor() {
        return ThreadPoolFactory.createBoundedExecutor("avail-io-", 8, 16, 100);
    }

    @Bean(name = "availabilityComputeExecutor")
    public ThreadPoolTaskExecutor availabilityComputeExecutor() {
        int cores = Math.max(2, Runtime.getRuntime().availableProcessors());
        return ThreadPoolFactory.createBoundedExecutor("avail-compute-", cores, cores * 2, 200);
    }

    @Bean(name = "auditEventExecutor")
    public ThreadPoolTaskExecutor auditEventExecutor() {
        return ThreadPoolFactory.createBoundedExecutor("audit-event-", 2, 4, 200);
    }
}
