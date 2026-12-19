package com.runloyal.common.web;

import com.runloyal.common.security.BearerTokenRelayInterceptor;
import io.micrometer.observation.ObservationRegistry;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.slf4j.MDC;
import org.springframework.http.client.ClientHttpRequestInterceptor;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

import java.net.http.HttpClient;
import java.time.Duration;

/**
 * Builder for service-to-service calls: bounded connect/read timeouts so a slow dependency cannot pin
 * request threads and DB connections, plus relay of the caller's bearer token and correlation id.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class InternalRestClients {

    public static RestClient.Builder builder(
            Duration connectTimeout, Duration readTimeout, ObservationRegistry observationRegistry
    ) {
        HttpClient httpClient = HttpClient.newBuilder()
                .connectTimeout(connectTimeout)
                .version(HttpClient.Version.HTTP_1_1)
                .build();
        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(readTimeout);
        return RestClient.builder()
                .observationRegistry(observationRegistry)
                .requestFactory(requestFactory)
                .requestInterceptor(new BearerTokenRelayInterceptor())
                .requestInterceptor(correlationIdRelay());
    }

    private static ClientHttpRequestInterceptor correlationIdRelay() {
        return (request, body, execution) -> {
            String correlationId = MDC.get(CorrelationIdFilter.MDC_KEY);
            if (correlationId != null) {
                request.getHeaders().set(CorrelationIdFilter.CORRELATION_ID_HEADER, correlationId);
            }
            return execution.execute(request, body);
        };
    }
}
