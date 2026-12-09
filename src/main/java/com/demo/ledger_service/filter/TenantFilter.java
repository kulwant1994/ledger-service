package com.demo.ledger_service.filter;

import com.demo.ledger_service.config.TenantContext;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.net.URI;
import java.util.regex.Pattern;

/**
 * Reads the X-Tenant-Id header once, for every /api/ request, before any controller runs.
 * A request without a valid tenant never reaches the code, so no endpoint can forget the check.
 */
@Component
public class TenantFilter extends OncePerRequestFilter {

    public static final String HEADER = "X-Tenant-Id";

    // Letters, digits and '-', 1 to 64 characters (the tenant_id column is VARCHAR(64)).
    // This also guarantees a real tenant can never equal TenantIdentifierResolver.NO_TENANT.
    private static final Pattern VALID_TENANT = Pattern.compile("[A-Za-z0-9-]{1,64}");

    private final ObjectMapper objectMapper;

    public TenantFilter(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    /**
     * Only the API needs a tenant (not e.g. Spring's /error page).
     * Not the payment webhook either: the provider sends no X-Tenant-Id header; the tenant is
     * in the signed body, and PaymentWebhookService sets it after checking the signature.
     */
    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String uri = request.getRequestURI();
        return !uri.startsWith("/api/") || uri.startsWith("/api/v1/webhooks/");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String tenantId = request.getHeader(HEADER);
        if (tenantId == null || !VALID_TENANT.matcher(tenantId).matches()) {
            // The controller advice does not see filter errors, so write the same JSON shape here.
            ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST,
                    "Missing or invalid header '" + HEADER + "' (letters, digits and '-', at most 64)");
            problem.setInstance(URI.create(request.getRequestURI()));
            response.setStatus(HttpStatus.BAD_REQUEST.value());
            response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
            objectMapper.writeValue(response.getOutputStream(), problem);
            return;
        }

        TenantContext.set(tenantId);
        try {
            chain.doFilter(request, response);
        } finally {
            TenantContext.clear();   // pooled threads: never leak this tenant into the next request
        }
    }
}
