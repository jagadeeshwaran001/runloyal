package com.runloyal.identity;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication(scanBasePackages = {"com.runloyal.identity", "com.runloyal.common"})
public class TenantIdentityApplication {
    public static void main(String[] args) {
        SpringApplication.run(TenantIdentityApplication.class, args);
    }
}
