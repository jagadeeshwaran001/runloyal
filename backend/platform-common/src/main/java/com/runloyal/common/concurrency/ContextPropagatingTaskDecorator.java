package com.runloyal.common.concurrency;

import com.runloyal.common.security.TenantContextHolder;
import com.runloyal.common.security.TenantPrincipal;
import org.slf4j.MDC;
import org.springframework.core.task.TaskDecorator;
import org.springframework.lang.NonNull;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.Map;

/**
 * Decorator pattern implementation that propagates {@link TenantPrincipal},
 * Spring {@link SecurityContext}, and SLF4J {@link MDC} across worker threads
 * and guarantees ThreadLocal cleanup in a finally block to prevent cross-tenant leaks.
 */
public class ContextPropagatingTaskDecorator implements TaskDecorator {

    @Override
    @NonNull
    public Runnable decorate(@NonNull Runnable runnable) {
        TenantPrincipal capturedTenant = TenantContextHolder.get().orElse(null);
        SecurityContext capturedSecurity = SecurityContextHolder.getContext();
        Map<String, String> capturedMdc = MDC.getCopyOfContextMap();

        return () -> {
            TenantPrincipal previousTenant = TenantContextHolder.get().orElse(null);
            SecurityContext previousSecurity = SecurityContextHolder.getContext();
            Map<String, String> previousMdc = MDC.getCopyOfContextMap();

            try {
                TenantContextHolder.set(capturedTenant);
                if (capturedSecurity != null) {
                    SecurityContextHolder.setContext(capturedSecurity);
                } else {
                    SecurityContextHolder.clearContext();
                }
                if (capturedMdc != null) {
                    MDC.setContextMap(capturedMdc);
                } else {
                    MDC.clear();
                }

                runnable.run();
            } finally {
                TenantContextHolder.set(previousTenant);
                if (previousSecurity != null) {
                    SecurityContextHolder.setContext(previousSecurity);
                } else {
                    SecurityContextHolder.clearContext();
                }
                if (previousMdc != null) {
                    MDC.setContextMap(previousMdc);
                } else {
                    MDC.clear();
                }
            }
        };
    }
}
