package com.runloyal.gateway.filter;

import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.util.List;
import java.util.UUID;

/**
 * Zero-trust edge filter:
 * 1. Strips any browser-supplied tenant/user identity headers to prevent spoofing.
 * 2. Guarantees an X-Correlation-Id header for distributed request tracing.
 */
@Component
public class UntrustedHeaderStripperFilter implements GlobalFilter, Ordered {

    public static final String CORRELATION_ID_HEADER = "X-Correlation-Id";
    private static final List<String> UNTRUSTED_HEADERS = List.of(
            "X-Tenant-Id",
            "X-User-Id",
            "X-User-Role"
    );

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        ServerHttpRequest request = exchange.getRequest();
        String existingCorrelationId = request.getHeaders().getFirst(CORRELATION_ID_HEADER);
        String correlationId = (existingCorrelationId == null || existingCorrelationId.isBlank())
                ? UUID.randomUUID().toString()
                : existingCorrelationId;

        ServerHttpRequest sanitized = request.mutate()
                .headers(headers -> {
                    UNTRUSTED_HEADERS.forEach(headers::remove);
                    headers.set(CORRELATION_ID_HEADER, correlationId);
                })
                .build();

        exchange.getResponse().getHeaders().set(CORRELATION_ID_HEADER, correlationId);
        return chain.filter(exchange.mutate().request(sanitized).build());
    }

    @Override
    public int getOrder() {
        return Ordered.HIGHEST_PRECEDENCE;
    }
}
