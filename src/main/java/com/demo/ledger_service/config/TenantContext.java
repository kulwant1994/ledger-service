package com.demo.ledger_service.config;

/**
 * The tenant of the request being handled on this thread.
 *
 * TenantFilter sets it from the X-Tenant-Id header and clears it when the request ends.
 * TenantIdentifierResolver hands it to Hibernate, which then filters every query by it.
 * A ThreadLocal works because Spring MVC handles one request on one thread from start to end.
 */
public final class TenantContext {

    private static final ThreadLocal<String> CURRENT = new ThreadLocal<>();

    private TenantContext() {
    }

    public static void set(String tenantId) {
        CURRENT.set(tenantId);
    }

    /** The current tenant, or null when none is set (startup, a background job, a bug). */
    public static String get() {
        return CURRENT.get();
    }

    /**
     * Must be called when the request ends (TenantFilter does it in finally).
     * Threads are reused from a pool: without this, the next request on the same thread
     * would start with the previous request's tenant.
     */
    public static void clear() {
        CURRENT.remove();
    }
}
