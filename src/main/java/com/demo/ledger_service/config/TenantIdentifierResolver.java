package com.demo.ledger_service.config;

import org.hibernate.cfg.AvailableSettings;
import org.hibernate.context.spi.CurrentTenantIdentifierResolver;
import org.springframework.boot.autoconfigure.orm.jpa.HibernatePropertiesCustomizer;
import org.springframework.stereotype.Component;

import java.util.Map;

/**
 * Tells Hibernate which tenant the current request belongs to.
 *
 * Hibernate asks this class every time it opens a session. With @TenantId on the entities it then:
 *  - adds "where tenant_id = ?" to every query (JPQL, derived repository methods, @Query),
 *  - fills in tenant_id on every insert.
 * So a developer who adds a new repository method gets the tenant filter without writing it.
 */
@Component
public class TenantIdentifierResolver implements CurrentTenantIdentifierResolver<String>, HibernatePropertiesCustomizer {

    /**
     * Used when no tenant is set (e.g. at startup, outside any request). It contains '<',
     * which TenantFilter never accepts, so a query run with it matches NO rows:
     * forgetting the tenant shows nothing instead of everything.
     */
    public static final String NO_TENANT = "<no-tenant>";

    @Override
    public String resolveCurrentTenantIdentifier() {
        String tenantId = TenantContext.get();
        return tenantId != null ? tenantId : NO_TENANT;
    }

    /** false: Spring opens a new session per transaction, so there is no long-lived session to re-check. */
    @Override
    public boolean validateExistingCurrentSessions() {
        return false;
    }

    /** Registers this class with Hibernate (the Spring Boot way to set a Hibernate property to a bean). */
    @Override
    public void customize(Map<String, Object> hibernateProperties) {
        hibernateProperties.put(AvailableSettings.MULTI_TENANT_IDENTIFIER_RESOLVER, this);
    }
}
