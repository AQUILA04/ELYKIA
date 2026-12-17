package com.optimize.elykia.ai.application.tools;

import com.optimize.elykia.ai.application.SchemaCatalogService;
import com.optimize.elykia.ai.application.SqlExecutionService;
import com.optimize.elykia.ai.application.SqlRowLevelFilter;
import com.optimize.elykia.ai.application.SqlValidator;
import com.optimize.elykia.ai.application.UserGuideRagService;
import com.optimize.elykia.ai.domain.AiUserContext;
import com.optimize.elykia.ai.domain.SqlQueryResult;
import com.optimize.elykia.ai.domain.SqlValidationException;
import com.optimize.elykia.ai.web.dto.GuideSourceDto;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.dao.DataAccessResourceFailureException;

import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AiAssistantToolsTest {

    private final UserGuideRagService guide = mock(UserGuideRagService.class);
    private final SchemaCatalogService catalog = mock(SchemaCatalogService.class);
    private final SqlValidator validator = mock(SqlValidator.class);
    private final SqlRowLevelFilter filter = mock(SqlRowLevelFilter.class);
    private final SqlExecutionService execution = mock(SqlExecutionService.class);
    private final AiAssistantTools tools = new AiAssistantTools(guide, catalog, validator, filter, execution);

    private final AiUserContext user = AiUserContext.builder().username("com001").build();
    private final AiAssistantTools.TurnArtifacts artifacts = new AiAssistantTools.TurnArtifacts();
    private final ToolContext context = new ToolContext(Map.of(
            AiAssistantTools.CTX_USER, user, AiAssistantTools.CTX_ARTIFACTS, artifacts));

    @Test
    void executesTheSecuredQueryAndKeepsOnlyASample() {
        List<Map<String, Object>> rows = IntStream.range(0, 25)
                .<Map<String, Object>>mapToObj(i -> Map.of("n", i))
                .toList();
        when(filter.apply("select n", user)).thenReturn("secured");
        when(execution.execute("secured")).thenReturn(
                SqlQueryResult.builder().rowCount(25).columns(List.of("n")).rows(rows).build());

        String answer = tools.executeReadOnlySql("select n", context);

        verify(validator).validate("select n", user);
        assertThat(answer).startsWith("SUCCESS | rowCount=25").contains("{n=19}").doesNotContain("{n=20}");
        assertThat(artifacts.getLastSql()).isEqualTo("select n");
        assertThat(artifacts.isUsedData()).isTrue();
    }

    @Test
    void rejectedQueryIsNeverExecuted() {
        doThrow(new SqlValidationException("table interdite")).when(validator).validate("select x", user);

        assertThat(tools.executeReadOnlySql("select x", context))
                .startsWith("SQL_VALIDATION_ERROR: table interdite");
        verify(execution, never()).execute("secured");
        assertThat(artifacts.isUsedData()).isFalse();
    }

    @Test
    void databaseFailureIsReportedToTheModel() {
        when(filter.apply("select y", user)).thenReturn("secured");
        when(execution.execute("secured"))
                .thenThrow(new DataAccessResourceFailureException("base indisponible"));

        assertThat(tools.executeReadOnlySql("select y", context))
                .startsWith("SQL_EXECUTION_ERROR: base indisponible");
    }

    @Test
    void searchesTheGuideForTheCurrentUser() {
        List<UserGuideRagService.GuideChunk> chunks = List.of();
        when(guide.searchChunks("mise", user)).thenReturn(chunks);
        when(guide.toSources(chunks)).thenReturn(List.of(mock(GuideSourceDto.class)));
        when(guide.buildContextText(chunks)).thenReturn("extrait");

        assertThat(tools.searchUserGuide("mise", context)).isEqualTo("extrait");
        assertThat(artifacts.getSources()).hasSize(1);
        assertThat(artifacts.isUsedGuide()).isTrue();
    }

    @Test
    void inspectsTheSchemaForTheCurrentUser() {
        when(catalog.inspectDomain("tontine", user)).thenReturn("tables");

        assertThat(tools.inspectSchema("tontine", context)).isEqualTo("tables");
    }

    @Test
    void refusesToRunWithoutAUser() {
        ToolContext anonymous = new ToolContext(Map.of());

        assertThatThrownBy(() -> tools.executeReadOnlySql("select 1", anonymous))
                .isInstanceOf(IllegalStateException.class);
    }
}
