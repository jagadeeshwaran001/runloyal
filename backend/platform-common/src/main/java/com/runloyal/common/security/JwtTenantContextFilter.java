package com.runloyal.common.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.runloyal.common.exception.GlobalExceptionHandler;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import io.github.resilience4j.ratelimiter.RequestNotPermitted;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.converter.json.ProblemDetailJacksonMixin;
import org.springframework.lang.NonNull;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;
import java.util.Optional;

/**
 * Resolves the server-trusted {@link TenantPrincipal} from a validated Okta JWT subject
 * and binds it to {@link TenantContextHolder} + Spring Security authorities.
 * Never reads or trusts any client-supplied tenantId header or parameter.
 */
@Slf4j
@RequiredArgsConstructor
public class JwtTenantContextFilter extends OncePerRequestFilter {

    private static final String MDC_TENANT_KEY = "tenantId";
    private static final ObjectMapper objectMapper =
            new ObjectMapper().addMixIn(ProblemDetail.class, ProblemDetailJacksonMixin.class);
    private final TenantIdentityPort tenantIdentityPort;

    @Override
    protected void doFilterInternal(
            @NonNull HttpServletRequest request,
            @NonNull HttpServletResponse response,
            @NonNull FilterChain filterChain
    ) throws ServletException, IOException {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication instanceof JwtAuthenticationToken jwtAuth && jwtAuth.isAuthenticated()) {
            String oktaSubject = jwtAuth.getToken().getSubject();
            Optional<TenantPrincipal> resolved;
            try {
                resolved = tenantIdentityPort.resolveByOktaSubject(oktaSubject);
            } catch (RequestNotPermitted ex) {
                log.warn("Tenant identity rate limit exceeded: {}", ex.getMessage());
                writeProblem(response, HttpStatus.TOO_MANY_REQUESTS, "RATE_LIMIT_EXCEEDED",
                        "Too many requests; please slow down and try again shortly");
                return;
            } catch (CallNotPermittedException ex) {
                log.warn("Tenant identity circuit breaker open: {}", ex.getCausingCircuitBreakerName());
                writeProblem(response, HttpStatus.SERVICE_UNAVAILABLE, "CIRCUIT_BREAKER_OPEN",
                        "Identity service is temporarily unavailable; try again shortly");
                return;
            } catch (RuntimeException ex) {
                log.warn("Tenant identity lookup failed: {}", ex.toString());
                writeProblem(response, HttpStatus.SERVICE_UNAVAILABLE, "IDENTITY_UNAVAILABLE",
                        "Identity service is temporarily unavailable; try again shortly");
                return;
            }
            if (resolved.isEmpty()) {
                writeProblem(response, HttpStatus.FORBIDDEN, "TENANT_USER_NOT_PROVISIONED",
                        "Authenticated user is not provisioned or active in any tenant");
                return;
            }

            TenantPrincipal principal = resolved.get();
            TenantContextHolder.set(principal);
            MDC.put(MDC_TENANT_KEY, principal.tenantId().toString());

            var authorities = List.of(new SimpleGrantedAuthority("ROLE_" + principal.role().name()));
            var enrichedAuth = new UsernamePasswordAuthenticationToken(principal, jwtAuth.getToken(), authorities);
            SecurityContextHolder.getContext().setAuthentication(enrichedAuth);
        }

        try {
            filterChain.doFilter(request, response);
        } finally {
            TenantContextHolder.clear();
            MDC.remove(MDC_TENANT_KEY);
        }
    }

    private void writeProblem(HttpServletResponse response, HttpStatus status, String code, String detail)
            throws IOException {
        ProblemDetail problem = GlobalExceptionHandler.problem(status, code, detail);
        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        objectMapper.writeValue(response.getOutputStream(), problem);
    }
}
