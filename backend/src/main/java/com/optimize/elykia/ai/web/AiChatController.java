package com.optimize.elykia.ai.web;

import com.optimize.common.entities.util.Response;
import com.optimize.common.entities.util.ResponseUtil;
import com.optimize.common.securities.security.agency.AgencyContext;
import com.optimize.elykia.ai.application.AiAuditService;
import com.optimize.elykia.ai.application.AiConversationService;
import com.optimize.elykia.ai.application.AiOrchestratorService;
import com.optimize.elykia.ai.application.AiRateLimiter;
import com.optimize.elykia.ai.application.AiUserContextBuilder;
import com.optimize.elykia.ai.domain.AiUserContext;
import com.optimize.elykia.ai.domain.SqlQueryResult;
import com.optimize.elykia.ai.web.dto.AiChatRequest;
import com.optimize.elykia.ai.web.dto.AiChatResponse;
import com.optimize.elykia.ai.web.dto.GuideSourceDto;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("api/v1/ai")
@RequiredArgsConstructor
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "Elykia IA")
@CrossOrigin
@ConditionalOnProperty(name = "elykia.ai.enabled", havingValue = "true")
@PreAuthorize("hasRole('ROLE_AI_CHAT')")
@Slf4j
public class AiChatController {

    private static final long SSE_TIMEOUT_MS = 180_000L;

    private final AiOrchestratorService orchestratorService;
    private final AiConversationService conversationService;
    private final AiUserContextBuilder userContextBuilder;
    private final AiRateLimiter rateLimiter;
    private final AiAuditService auditService;

    @PostMapping("/chat")
    @Operation(summary = "Envoyer un message dans une session de conversation")
    public ResponseEntity<Response> chat(@Valid @RequestBody AiChatRequest request) {
        AiUserContext context = userContextBuilder.build();
        rateLimiter.check(context.getUserId());
        long start = System.currentTimeMillis();
        try {
            conversationService.getConversation(request.getConversationId(), context.getUserId());
            AiChatResponse response = orchestratorService.process(request.getConversationId(), request.getMessage());
            auditService.logChat(context.getUserId(), context.getUsername(), request.getConversationId(),
                    request.getMessage(), response, System.currentTimeMillis() - start);
            return new ResponseEntity<>(ResponseUtil.successResponse(response), HttpStatus.OK);
        } catch (RuntimeException ex) {
            auditService.logError(context.getUserId(), context.getUsername(), request.getConversationId(),
                    request.getMessage(), ex.getMessage(), System.currentTimeMillis() - start);
            throw ex;
        }
    }

    @PostMapping(value = "/chat/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    @Operation(summary = "Envoyer un message avec réponse en streaming SSE (Virtual Thread)")
    public SseEmitter chatStream(@Valid @RequestBody AiChatRequest request) {
        AiUserContext context = userContextBuilder.build();
        rateLimiter.check(context.getUserId());
        conversationService.getConversation(request.getConversationId(), context.getUserId());

        SseEmitter emitter = new SseEmitter(SSE_TIMEOUT_MS);
        SecurityContext securityContext = SecurityContextHolder.getContext();
        Long agencyId = AgencyContext.getCurrentAgencyId();
        long start = System.currentTimeMillis();

        Thread.ofVirtual()
                .name("ai-chat-sse-" + context.getUserId())
                .start(() -> {
                    SecurityContextHolder.setContext(securityContext);
                    if (agencyId != null) {
                        AgencyContext.setCurrentAgencyId(agencyId);
                    }
                    try {
                        orchestratorService.processStream(
                                request.getConversationId(),
                                request.getMessage(),
                                context,
                                new SseStreamSink(emitter, context, request, start));
                    } finally {
                        AgencyContext.clear();
                        SecurityContextHolder.clearContext();
                    }
                });

        return emitter;
    }

    private final class SseStreamSink implements AiOrchestratorService.StreamSink {
        private final SseEmitter emitter;
        private final AiUserContext context;
        private final AiChatRequest request;
        private final long startMs;

        SseStreamSink(SseEmitter emitter, AiUserContext context, AiChatRequest request, long startMs) {
            this.emitter = emitter;
            this.context = context;
            this.request = request;
            this.startMs = startMs;
        }

        @Override
        public void onStatus(String step) {
            send("status", Map.of("step", step));
        }

        @Override
        public void onData(SqlQueryResult result, String exposedSql) {
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("rowCount", result.getRowCount());
            payload.put("columns", result.getColumns());
            payload.put("preview", result.getRows());
            if (exposedSql != null) {
                payload.put("sql", exposedSql);
            }
            send("data", payload);
        }

        @Override
        public void onSources(List<GuideSourceDto> sources) {
            send("sources", sources != null ? sources : List.of());
        }

        @Override
        public void onToken(String text) {
            send("token", Map.of("text", text));
        }

        @Override
        public void onDone(AiChatResponse response) {
            auditService.logChat(context.getUserId(), context.getUsername(), request.getConversationId(),
                    request.getMessage(), response, System.currentTimeMillis() - startMs);
            send("done", response);
            emitter.complete();
        }

        @Override
        public void onError(String message) {
            auditService.logError(context.getUserId(), context.getUsername(), request.getConversationId(),
                    request.getMessage(), message, System.currentTimeMillis() - startMs);
            send("error", Map.of("message", message));
            emitter.complete();
        }

        private void send(String eventName, Object data) {
            try {
                emitter.send(SseEmitter.event().name(eventName).data(data, MediaType.APPLICATION_JSON));
            } catch (IOException | IllegalStateException e) {
                log.debug("SSE client disconnected during event {}: {}", eventName, e.getMessage());
            }
        }
    }
}
