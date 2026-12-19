package com.runloyal.catalog;

import com.runloyal.common.web.InternalRestClients;
import io.micrometer.observation.ObservationRegistry;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.cloud.client.loadbalancer.LoadBalanced;
import org.springframework.context.annotation.Bean;
import org.springframework.web.client.RestClient;

import java.time.Clock;
import java.time.Duration;

@SpringBootApplication(scanBasePackages = {"com.runloyal.catalog", "com.runloyal.common"})
public class CatalogStaffApplication {
    public static void main(String[] args) {
        SpringApplication.run(CatalogStaffApplication.class, args);
    }

    @Bean
    @LoadBalanced
    public RestClient.Builder loadBalancedRestClientBuilder(
            @Value("${app.http.connect-timeout:2s}") Duration connectTimeout,
            @Value("${app.http.read-timeout:5s}") Duration readTimeout,
            ObservationRegistry observationRegistry
    ) {
        return InternalRestClients.builder(connectTimeout, readTimeout, observationRegistry);
    }

    @Bean
    @ConditionalOnMissingBean
    public Clock clock() {
        return Clock.systemUTC();
    }
}
