package com.optimize.elykia.ai.infrastructure.llm;

import com.google.genai.errors.ApiException;
import com.optimize.elykia.ai.domain.AiBillingUnavailableException;
import com.optimize.elykia.ai.domain.AiProviderUnavailableException;
import com.optimize.elykia.ai.infrastructure.config.AiProperties;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.retry.TransientAiException;
import org.springframework.core.retry.RetryException;
import org.springframework.core.retry.RetryPolicy;
import org.springframework.core.retry.RetryTemplate;
import org.springframework.web.client.HttpStatusCodeException;
import org.springframework.web.client.ResourceAccessException;
import reactor.core.publisher.Flux;
import reactor.util.retry.Retry;

import java.time.Duration;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.Semaphore;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Décore un {@link ChatModel} pour absorber les throttles et pannes transitoires
 * sur l'ensemble des providers (Gemini, OpenAI, Anthropic, DeepSeek, Ollama) :
 * - {@link RetryTemplate} / {@link RetryPolicy} natifs Spring Framework 7 (backoff exponentiel + jitter),
 * - limitation de concurrence via {@link Semaphore} (compatible Virtual Threads Java 25),
 * - retry Reactor sur {@link #stream(Prompt)},
 * - distinction explicite du blocage de facturation ({@link AiBillingUnavailableException}).
 */
@Slf4j
public class ResilientChatModel implements ChatModel {

    static final String UNAVAILABLE_MESSAGE =
            "Le service d'IA est momentanément saturé. Réessayez dans quelques instants.";

    static final String BILLING_MESSAGE =
            "Un problème de facturation empêche l'assistant de répondre pour le moment. "
                    + "Votre question est enregistrée dans cette discussion : vous pouvez la copier "
                    + "et la renvoyer lorsque le service sera rétabli.";

    private static final String BILLING_DENIAL_MARKER = "dunning";
    private static final String PERMISSION_DENIED_STATUS = "PERMISSION_DENIED";

    private static final Set<String> RETRYABLE_STATUSES = Set.of(
            "RESOURCE_EXHAUSTED",
            "UNAVAILABLE",
            "DEADLINE_EXCEEDED",
            "OVERLOADED_ERROR",
            "RATE_LIMIT_ERROR");

    private static final Set<Integer> RETRYABLE_HTTP_CODES = Set.of(429, 500, 502, 503, 504, 529);
    private static final int MAX_CAUSE_DEPTH = 10;

    private final ChatModel delegate;
    private final AiProperties.Retry retryConfig;
    private final RetryTemplate retryTemplate;
    private final Semaphore concurrencyLimiter;

    public ResilientChatModel(ChatModel delegate, AiProperties.Retry retryConfig) {
        this(delegate, retryConfig, 10);
    }

    public ResilientChatModel(ChatModel delegate, AiProperties.Retry retryConfig, int maxConcurrentCalls) {
        this.delegate = delegate;
        this.retryConfig = retryConfig;
        this.concurrencyLimiter = new Semaphore(Math.max(1, maxConcurrentCalls), true);

        long maxRetries = Math.max(0, retryConfig.getMaxAttempts() - 1L);
        RetryPolicy policy = RetryPolicy.builder()
                .maxRetries(maxRetries)
                .delay(Duration.ofMillis(Math.max(1, retryConfig.getInitialBackoffMs())))
                .multiplier(Math.max(1.0, retryConfig.getBackoffMultiplier()))
                .maxDelay(Duration.ofMillis(Math.max(1, retryConfig.getMaxBackoffMs())))
                .jitter(Duration.ofMillis(Math.max(0, retryConfig.getJitterMs())))
                .predicate(ResilientChatModel::isRetryable)
                .build();
        this.retryTemplate = new RetryTemplate(policy);
    }

    @Override
    public ChatResponse call(Prompt prompt) {
        acquirePermit();
        try {
            ChatResponse response = retryTemplate.execute(() -> {
                try {
                    return delegate.call(prompt);
                } catch (RuntimeException e) {
                    if (isBillingDenial(e)) {
                        log.warn("ai.provider.billing_denied", e);
                        throw new AiBillingUnavailableException(BILLING_MESSAGE, e);
                    }
                    String code = retryableCode(e);
                    if (code != null) {
                        log.warn("ai.provider.throttled code={}", code);
                    }
                    throw e;
                }
            });
            recordUsage(response);
            return response;
        } catch (RetryException ex) {
            Throwable cause = ex.getCause() != null ? ex.getCause() : ex;
            if (cause instanceof AiBillingUnavailableException billing) {
                throw billing;
            }
            if (isRetryable(cause)) {
                log.warn("ai.provider.unavailable attempts={} cause={}",
                        retryConfig.getMaxAttempts(), cause.getMessage(), cause);
                throw new AiProviderUnavailableException(UNAVAILABLE_MESSAGE, cause);
            }
            if (cause instanceof RuntimeException runtime) {
                throw runtime;
            }
            throw new AiProviderUnavailableException(UNAVAILABLE_MESSAGE, cause);
        } finally {
            concurrencyLimiter.release();
        }
    }

    @Override
    public Flux<ChatResponse> stream(Prompt prompt) {
        long maxRetries = Math.max(0, retryConfig.getMaxAttempts() - 1L);
        // Après le premier fragment, un réessai répéterait le texte déjà affiché : on n'en fait plus.
        AtomicBoolean emitted = new AtomicBoolean();
        return Flux.defer(() -> delegate.stream(prompt))
                .doOnNext(response -> emitted.set(true))
                .retryWhen(Retry.backoff(maxRetries, Duration.ofMillis(Math.max(1, retryConfig.getInitialBackoffMs())))
                        .maxBackoff(Duration.ofMillis(Math.max(1, retryConfig.getMaxBackoffMs())))
                        .jitter(0.25)
                        .filter(err -> !emitted.get() && isRetryable(err))
                        .onRetryExhaustedThrow((spec, signal) ->
                                new AiProviderUnavailableException(UNAVAILABLE_MESSAGE, signal.failure())))
                .onErrorMap(ResilientChatModel::isBillingDenial,
                        err -> new AiBillingUnavailableException(BILLING_MESSAGE, err));
    }

    @Override
    public ChatOptions getOptions() {
        return delegate.getOptions();
    }

    private static void recordUsage(ChatResponse response) {
        if (response != null && response.getMetadata() != null && response.getMetadata().getUsage() != null) {
            AiUsageTracker.add(response.getMetadata().getUsage().getPromptTokens(),
                    response.getMetadata().getUsage().getCompletionTokens());
        }
    }

    private void acquirePermit() {
        try {
            concurrencyLimiter.acquire();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new AiProviderUnavailableException(UNAVAILABLE_MESSAGE, e);
        }
    }

    private static boolean isRetryable(Throwable error) {
        return !isBillingDenial(error) && retryableCode(error) != null;
    }

    static String retryableCode(Throwable error) {
        Throwable cause = error;
        for (int depth = 0; cause != null && depth < MAX_CAUSE_DEPTH; depth++) {
            if (cause instanceof TransientAiException) {
                return "TRANSIENT_AI";
            }
            if (cause instanceof ResourceAccessException) {
                return "NETWORK_IO";
            }
            if (cause instanceof HttpStatusCodeException httpEx) {
                int code = httpEx.getStatusCode().value();
                if (RETRYABLE_HTTP_CODES.contains(code)) {
                    return "HTTP_" + code;
                }
            }
            if (cause instanceof ApiException apiException) {
                String status = apiException.status();
                if (status != null) {
                    String normalized = status.trim().toUpperCase(Locale.ROOT);
                    if (RETRYABLE_STATUSES.contains(normalized)) {
                        return normalized;
                    }
                }
                if (RETRYABLE_HTTP_CODES.contains(apiException.code())) {
                    return "HTTP_" + apiException.code();
                }
            }
            Throwable next = cause.getCause();
            cause = next == cause ? null : next;
        }
        return null;
    }

    static boolean isBillingDenial(Throwable error) {
        boolean permissionDenied = false;
        boolean dunning = false;
        Throwable cause = error;
        for (int depth = 0; cause != null && depth < MAX_CAUSE_DEPTH; depth++) {
            if (cause instanceof ApiException apiException) {
                if (apiException.code() == 403
                        || PERMISSION_DENIED_STATUS.equalsIgnoreCase(apiException.status())) {
                    permissionDenied = true;
                }
                String apiMessage = apiException.message();
                if (apiMessage != null && apiMessage.toLowerCase(Locale.ROOT).contains(BILLING_DENIAL_MARKER)) {
                    dunning = true;
                }
            }
            String message = cause.getMessage();
            if (message != null && message.toLowerCase(Locale.ROOT).contains(BILLING_DENIAL_MARKER)) {
                dunning = true;
            }
            Throwable next = cause.getCause();
            cause = next == cause ? null : next;
        }
        return permissionDenied && dunning;
    }
}
