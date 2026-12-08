package com.demo.ledger_service;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;


@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class RequiredBehaviourTests {

    private static final String ENTRIES = "/api/v1/journal-entries";

    private static final String BALANCED = """
            {
              "entryDate": "2026-09-15",
              "description": "Customer payment received",
              "lines": [
                { "accountCode": "1000-BANK",  "amount": "10000.00", "direction": "DEBIT" },
                { "accountCode": "4000-SALES", "amount": "10000.00", "direction": "CREDIT" }
              ]
            }
            """;

    @Autowired
    private MockMvc mockMvc;

    /** Required: an entry whose debits and credits do not match is rejected, and nothing is saved. */
    @Test
    void unbalancedEntryIsRejected() throws Exception {
        String tenant = newTenant();
        String unbalanced = """
                {
                  "entryDate": "2026-09-15",
                  "description": "Does not balance",
                  "lines": [
                    { "accountCode": "1000-BANK",  "amount": "10000.00", "direction": "DEBIT" },
                    { "accountCode": "4000-SALES", "amount": "9999.99",  "direction": "CREDIT" }
                  ]
                }
                """;

        mockMvc.perform(post(ENTRIES)
                        .header("X-Tenant-Id", tenant)
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(unbalanced))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.detail").value("Total debits (10000.00) must equal total credits (9999.99)"));

        // Nothing reached the database.
        mockMvc.perform(get(ENTRIES).header("X-Tenant-Id", tenant))
                .andExpect(jsonPath("$.totalElements").value(0));
    }

    /** Required: sending the same request twice (a retry after a timeout) creates only one entry. */
    @Test
    void sameRequestTwiceCreatesOneEntry() throws Exception {
        String tenant = newTenant();
        String key = UUID.randomUUID().toString();

        String first = mockMvc.perform(post(ENTRIES)
                        .header("X-Tenant-Id", tenant)
                        .header("Idempotency-Key", key)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(BALANCED))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        Integer firstId = JsonPath.read(first, "$.id");

        // The retry returns the SAME entry with 200 instead of creating a second one.
        mockMvc.perform(post(ENTRIES)
                        .header("X-Tenant-Id", tenant)
                        .header("Idempotency-Key", key)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(BALANCED))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(firstId));

        mockMvc.perform(get(ENTRIES).header("X-Tenant-Id", tenant))
                .andExpect(jsonPath("$.totalElements").value(1));
    }

    /** Required: one tenant cannot read, reverse or otherwise affect another tenant's data. */
    @Test
    void tenantCannotReachAnotherTenantsData() throws Exception {
        String acme = newTenant();
        String globex = newTenant();

        String created = mockMvc.perform(post(ENTRIES)
                        .header("X-Tenant-Id", acme)
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(BALANCED))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        Integer acmeEntryId = JsonPath.read(created, "$.id");

        // globex cannot read it: 404, the same as an entry that does not exist.
        mockMvc.perform(get(ENTRIES + "/" + acmeEntryId).header("X-Tenant-Id", globex))
                .andExpect(status().isNotFound());

        // globex cannot reverse it.
        mockMvc.perform(post(ENTRIES + "/" + acmeEntryId + "/reverse").header("X-Tenant-Id", globex))
                .andExpect(status().isNotFound());

        // globex does not see it in its list or in its balance.
        mockMvc.perform(get(ENTRIES).header("X-Tenant-Id", globex))
                .andExpect(jsonPath("$.totalElements").value(0));
        mockMvc.perform(get("/api/v1/accounts/1000-BANK/balance").header("X-Tenant-Id", globex))
                .andExpect(jsonPath("$.balance").value("0.00"));

        // acme's entry is untouched: still readable, and not reversed by globex's attempt.
        mockMvc.perform(get(ENTRIES + "/" + acmeEntryId).header("X-Tenant-Id", acme))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/accounts/1000-BANK/balance").header("X-Tenant-Id", acme))
                .andExpect(jsonPath("$.balance").value("10000.00"));
    }

    /** A fresh tenant id per test (letters, digits and '-', as TenantFilter requires). */
    private static String newTenant() {
        return "t-" + UUID.randomUUID();
    }
}
