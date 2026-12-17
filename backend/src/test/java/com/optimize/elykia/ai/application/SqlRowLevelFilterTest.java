package com.optimize.elykia.ai.application;

import com.optimize.elykia.ai.domain.AiUserContext;
import com.optimize.elykia.ai.domain.SqlValidationException;
import com.optimize.elykia.ai.infrastructure.config.AiProperties;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class SqlRowLevelFilterTest {

    private final SqlRowLevelFilter filter = filter();

    private static SqlRowLevelFilter filter() {
        SchemaCatalogService catalog = mock(SchemaCatalogService.class);
        when(catalog.isTableAllowed(anyString(), any())).thenReturn(true);
        AiSqlSandbox sandbox = mock(AiSqlSandbox.class);
        Map<String, Set<String>> tables = new LinkedHashMap<>();
        tables.put("credit", Set.of("id", "collector", "agency_id"));
        tables.put("expense", Set.of("id", "amount", "agency_id"));
        when(sandbox.tables()).thenReturn(tables);
        return new SqlRowLevelFilter(catalog, sandbox, new AiProperties());
    }

    private static AiUserContext commercial(Long agencyId) {
        return AiUserContext.builder().username("j'doe").collectorScoped(true)
                .agencyScoped(true).agencyId(agencyId).build();
    }

    @Test
    void shadowsTablesWithScopedCtesAndCapsRows() {
        String result = filter.apply("SELECT (SELECT COUNT(*) FROM credit) LIMIT 999999;", commercial(42L));

        assertTrue(result.contains("\"credit\" AS (SELECT * FROM public.credit WHERE (collector = 'j''doe')"
                + " AND agency_id = 42)"), result);
        assertTrue(result.contains("\"expense\" AS (SELECT * FROM public.expense WHERE FALSE AND agency_id = 42)"),
                result);
        assertTrue(result.endsWith(") AS ai_result LIMIT 500"), result);
    }

    @Test
    void addsNoScopeForGlobalProfile() {
        String result = filter.apply("SELECT COUNT(*) FROM credit",
                AiUserContext.builder().username("admin").build());

        assertFalse(result.startsWith("WITH"), result);
    }

    @Test
    void rejectsAgencyScopedUserWithoutAgency() {
        assertThrows(SqlValidationException.class, () -> filter.apply("SELECT 1", commercial(null)));
    }
}
