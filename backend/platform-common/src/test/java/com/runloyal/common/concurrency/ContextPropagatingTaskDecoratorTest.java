package com.runloyal.common.concurrency;

import com.runloyal.common.security.TenantContextHolder;
import com.runloyal.common.security.TenantPrincipal;
import com.runloyal.common.security.UserRole;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

import static org.assertj.core.api.Assertions.assertThat;

class ContextPropagatingTaskDecoratorTest {

    @Test
    void propagatesTenantAndMdcAcrossSharedPoolWithZeroCrossTenantLeakage() {
        ThreadPoolTaskExecutor executor = ThreadPoolFactory.createBoundedExecutor("test-pool-", 2, 2, 50);

        UUID tenantAId = UUID.randomUUID();
        UUID tenantBId = UUID.randomUUID();
        TenantPrincipal tenantA = new TenantPrincipal(
                UUID.randomUUID(), tenantAId, "Happy Paws", "sub-a",
                "admin@happypaws.test", "Admin A", UserRole.TENANT_ADMIN, ZoneId.of("America/New_York"));
        TenantPrincipal tenantB = new TenantPrincipal(
                UUID.randomUUID(), tenantBId, "Paws & Play", "sub-b",
                "admin@pawsplay.test", "Admin B", UserRole.TENANT_ADMIN, ZoneId.of("America/Los_Angeles"));

        try {
            List<CompletableFuture<Boolean>> futures = new ArrayList<>();
            for (int i = 0; i < 40; i++) {
                boolean isA = (i % 2 == 0);
                TenantPrincipal expected = isA ? tenantA : tenantB;
                String expectedCorr = "corr-" + i;

                TenantContextHolder.set(expected);
                MDC.put("correlationId", expectedCorr);

                futures.add(CompletableFuture.supplyAsync(() -> {
                    UUID actualTenant = TenantContextHolder.requireTenantId();
                    String actualCorr = MDC.get("correlationId");
                    return actualTenant.equals(expected.tenantId()) && expectedCorr.equals(actualCorr);
                }, executor));

                TenantContextHolder.clear();
                MDC.clear();
            }

            List<Boolean> results = futures.stream().map(CompletableFuture::join).toList();
            assertThat(results).containsOnly(true);
            assertThat(TenantContextHolder.get()).isEmpty();
        } finally {
            executor.shutdown();
            TenantContextHolder.clear();
            MDC.clear();
        }
    }
}
