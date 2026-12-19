package com.runloyal.gateway.filter;

import org.junit.jupiter.api.Test;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

class UntrustedHeaderStripperFilterTest {

    @Test
    void stripsSpoofedTenantAndUserHeadersAndAddsCorrelationId() {
        UntrustedHeaderStripperFilter filter = new UntrustedHeaderStripperFilter();

        MockServerHttpRequest request = MockServerHttpRequest.get("/api/services")
                .header("X-Tenant-Id", "spoofed-tenant-b")
                .header("X-User-Id", "spoofed-user")
                .header("X-User-Role", "TENANT_ADMIN")
                .header(HttpHeaders.AUTHORIZATION, "Bearer valid-token")
                .build();

        MockServerWebExchange exchange = MockServerWebExchange.from(request);
        AtomicReference<ServerWebExchange> captured = new AtomicReference<>();

        GatewayFilterChain chain = ex -> {
            captured.set(ex);
            return Mono.empty();
        };

        filter.filter(exchange, chain).block();

        HttpHeaders forwardedHeaders = captured.get().getRequest().getHeaders();
        assertThat(forwardedHeaders.containsKey("X-Tenant-Id")).isFalse();
        assertThat(forwardedHeaders.containsKey("X-User-Id")).isFalse();
        assertThat(forwardedHeaders.containsKey("X-User-Role")).isFalse();
        assertThat(forwardedHeaders.getFirst(HttpHeaders.AUTHORIZATION)).isEqualTo("Bearer valid-token");
        assertThat(forwardedHeaders.getFirst(UntrustedHeaderStripperFilter.CORRELATION_ID_HEADER)).isNotBlank();
    }
}
