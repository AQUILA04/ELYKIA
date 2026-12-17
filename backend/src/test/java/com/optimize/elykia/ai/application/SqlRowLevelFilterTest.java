package com.optimize.elykia.ai.application;

import com.optimize.elykia.ai.domain.AiUserContext;
import com.optimize.elykia.ai.domain.SqlValidationException;
import com.optimize.elykia.ai.infrastructure.config.AiProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SqlRowLevelFilterTest {

    @Mock
    private SchemaCatalogService schemaCatalogService;

    private SqlRowLevelFilter filter;

    @BeforeEach
    void setUp() {
        AiProperties properties = new AiProperties();
        properties.getSql().setMaxRows(500);
        filter = new SqlRowLevelFilter(schemaCatalogService, properties);
    }

    @Test
    void injectsCollectorAndAgencyFilterForPromoter() {
        when(schemaCatalogService.tablesWithRowLevelFilter()).thenReturn(
                Map.of("credit_timeline", "collector", "credit", "collector"));
        when(schemaCatalogService.tablesWithAgencyFilter()).thenReturn(Set.of("credit_timeline", "credit"));
        AiUserContext ctx = AiUserContext.builder()
                .username("jdoe")
                .collectorScoped(true)
                .agencyScoped(true)
                .agencyId(42L)
                .today(LocalDate.now())
                .build();
        String sql = "SELECT SUM(amount) FROM credit_timeline GROUP BY collector";
        String result = filter.apply(sql, ctx).toLowerCase();
        assertTrue(result.contains("credit_timeline.collector = 'jdoe'"), result);
        assertTrue(result.contains("credit_timeline.agency_id = 42"), result);
        assertTrue(result.contains("limit 500"), result);
    }

    @Test
    void parenthesizesOrClauseToPreventBypass() {
        when(schemaCatalogService.tablesWithRowLevelFilter()).thenReturn(Map.of("credit", "collector"));
        AiUserContext ctx = AiUserContext.builder()
                .username("jdoe")
                .collectorScoped(true)
                .agencyScoped(false)
                .today(LocalDate.now())
                .build();
        String sql = "SELECT * FROM credit c WHERE c.status = 'INPROGRESS' OR 1 = 1";
        String result = filter.apply(sql, ctx);
        assertTrue(result.contains("(c.status = 'INPROGRESS' OR 1 = 1)"), result);
        assertTrue(result.contains("c.collector = 'jdoe'"), result);
    }

    @Test
    void capsExcessiveLimit() {
        AiUserContext ctx = AiUserContext.builder()
                .username("admin")
                .collectorScoped(false)
                .agencyScoped(false)
                .today(LocalDate.now())
                .build();
        String result = filter.apply("SELECT id FROM credit LIMIT 999999", ctx).toLowerCase();
        assertTrue(result.contains("limit 500"), result);
        assertFalse(result.contains("999999"), result);
    }

    @Test
    void rejectsAgencyScopedUserWithoutAgencyId() {
        AiUserContext ctx = AiUserContext.builder()
                .username("jdoe")
                .collectorScoped(true)
                .agencyScoped(true)
                .agencyId(null)
                .today(LocalDate.now())
                .build();
        assertThrows(SqlValidationException.class, () -> filter.apply("SELECT * FROM credit", ctx));
    }

    @Test
    void noFilterForAdmin() {
        AiUserContext ctx = AiUserContext.builder()
                .username("admin")
                .collectorScoped(false)
                .agencyScoped(false)
                .today(LocalDate.now())
                .build();
        String sql = "SELECT COUNT(*) FROM credit";
        String result = filter.apply(sql, ctx);
        assertFalse(result.contains("collector = 'admin'"));
        assertTrue(result.toLowerCase().contains("limit 500"));
    }
}
