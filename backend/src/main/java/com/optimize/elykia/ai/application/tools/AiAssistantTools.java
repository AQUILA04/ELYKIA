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
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Outils Spring AI 2.1 exposés à {@code ToolCallingAdvisor} en mode agentique.
 * <p>
 * SÉCURITÉ : {@link AiUserContext} est transmis exclusivement via {@link ToolContext}
 * (invisible et non falsifiable par le LLM).
 */
@Component
@ConditionalOnProperty(name = "elykia.ai.enabled", havingValue = "true")
@RequiredArgsConstructor
@Slf4j
public class AiAssistantTools {

    public static final String CTX_USER = "elykiaUserContext";
    public static final String CTX_ARTIFACTS = "elykiaTurnArtifacts";

    @Getter
    public static class TurnArtifacts {
        private SqlQueryResult lastSqlResult;
        private String lastSql;
        private final List<GuideSourceDto> sources = new ArrayList<>();
        private boolean usedData;
        private boolean usedGuide;

        public void recordSql(String sql, SqlQueryResult result) {
            this.lastSql = sql;
            this.lastSqlResult = result;
            this.usedData = true;
        }

        public void addSources(List<GuideSourceDto> newSources) {
            if (newSources != null) {
                this.sources.addAll(newSources);
            }
            this.usedGuide = true;
        }
    }

    private final UserGuideRagService userGuideRagService;
    private final SchemaCatalogService schemaCatalogService;
    private final SqlValidator sqlValidator;
    private final SqlRowLevelFilter sqlRowLevelFilter;
    private final SqlExecutionService sqlExecutionService;

    @Tool(description = "Recherche des procédures et règles métier dans le guide utilisateur ELYKIA autorisé pour l'utilisateur courant.")
    public String searchUserGuide(
            @ToolParam(description = "Question ou mots-clés à rechercher dans le guide utilisateur") String query,
            ToolContext toolContext) {
        AiUserContext user = requireUser(toolContext);
        List<UserGuideRagService.GuideChunk> chunks = userGuideRagService.searchChunks(query, user);
        TurnArtifacts artifacts = getArtifacts(toolContext);
        if (artifacts != null) {
            artifacts.addSources(userGuideRagService.toSources(chunks));
        }
        return userGuideRagService.buildContextText(chunks);
    }

    @Tool(description = "Inspecte les tables et colonnes PostgreSQL autorisées pour un domaine métier (credit, recouvrement, tontine, stock, finance, rapports) ou un mot-clé.")
    public String inspectSchema(
            @ToolParam(description = "Nom du domaine métier ou mot-clé métier") String domainOrKeyword,
            ToolContext toolContext) {
        AiUserContext user = requireUser(toolContext);
        return schemaCatalogService.inspectDomain(domainOrKeyword, user);
    }

    @Tool(description = "Exécute une requête PostgreSQL SELECT en lecture seule sur les tables autorisées. Les filtres de sécurité (agence et commercial) et LIMIT <= 500 sont appliqués automatiquement.")
    public String executeReadOnlySql(
            @ToolParam(description = "Requête SQL SELECT PostgreSQL valide sans markdown") String sql,
            ToolContext toolContext) {
        AiUserContext user = requireUser(toolContext);
        try {
            sqlValidator.validate(sql, user);
            String secured = sqlRowLevelFilter.apply(sql, user);
            SqlQueryResult result = sqlExecutionService.execute(secured);
            TurnArtifacts artifacts = getArtifacts(toolContext);
            if (artifacts != null) {
                artifacts.recordSql(secured, result);
            }
            List<Map<String, Object>> rows = result.getRows() != null ? result.getRows() : List.of();
            List<Map<String, Object>> sample = rows.size() > 20 ? rows.subList(0, 20) : rows;
            return "SUCCESS | rowCount=" + result.getRowCount()
                    + " | columns=" + result.getColumns()
                    + " | sample=" + sample;
        } catch (SqlValidationException e) {
            return "SQL_VALIDATION_ERROR: " + e.getMessage() + " — Corrige la requête et réessaie.";
        } catch (DataAccessException e) {
            String msg = e.getMostSpecificCause().getMessage();
            log.warn("Agentic SQL execution failed: {}", msg);
            return "SQL_EXECUTION_ERROR: " + msg + " — Corrige la requête et réessaie.";
        }
    }

    private static AiUserContext requireUser(ToolContext toolContext) {
        if (toolContext == null || !(toolContext.getContext().get(CTX_USER) instanceof AiUserContext user)) {
            throw new IllegalStateException("AiUserContext absent du ToolContext.");
        }
        return user;
    }

    private static TurnArtifacts getArtifacts(ToolContext toolContext) {
        if (toolContext != null && toolContext.getContext().get(CTX_ARTIFACTS) instanceof TurnArtifacts artifacts) {
            return artifacts;
        }
        return null;
    }
}
