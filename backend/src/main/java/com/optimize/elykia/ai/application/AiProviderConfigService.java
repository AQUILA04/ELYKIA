package com.optimize.elykia.ai.application;

import com.optimize.common.securities.config.ClusterInitLock;
import com.optimize.common.securities.redis.SharedRedis;
import jakarta.annotation.PostConstruct;
import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.elykia.ai.domain.AiProviderConfig;
import com.optimize.elykia.ai.infrastructure.config.AiProperties;
import com.optimize.elykia.ai.infrastructure.persistence.AiProviderConfigRepository;
import com.optimize.elykia.ai.infrastructure.security.AiSecretCipher;
import com.optimize.elykia.ai.web.dto.AiProviderConfigDto;
import com.optimize.elykia.ai.web.dto.AiProviderConfigUpdateRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.event.EventListener;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionalEventListener;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.UUID;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Gère la configuration des fournisseurs LLM dans {@code ai_provider_config}.
 * <p>
 * Source primaire : les variables d'environnement / propriétés Spring peuplent la table
 * au premier démarrage (uniquement pour les lignes absentes). Ensuite, les modifications
 * effectuées depuis l'interface d'administration priment sans redémarrage.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class AiProviderConfigService {

    public static final Set<String> SUPPORTED_PROVIDERS = Set.of(
            "stub", "ollama", "gemini", "openai", "anthropic", "deepseek"
    );

    public record ResolvedProvider(String provider, String model, String baseUrl,
                                   String apiKey, String projectId, String location) {}

    /** {@code remote} : changement validé sur une autre instance. */
    public record ProviderConfigChangedEvent(String provider, boolean remote) {
        public ProviderConfigChangedEvent(String provider) {
            this(provider, false);
        }
    }

    private final AiProviderConfigRepository repository;
    private final AiSecretCipher cipher;
    private final AiProperties aiProperties;
    private final Environment environment;
    private final Clock clock;
    private final ApplicationEventPublisher eventPublisher;
    private final ClusterInitLock clusterInitLock;
    private final SharedRedis redis;

    private static final String CHANNEL = "ai-provider";
    private final String instanceId = UUID.randomUUID().toString();
    private final AtomicReference<ResolvedProvider> activeCache = new AtomicReference<>();
    private final AtomicLong cacheGeneration = new AtomicLong();

    @EventListener(ApplicationReadyEvent.class)
    @Transactional
    public void seedFromEnvironmentIfMissing() {
        clusterInitLock.run(this::seedMissingProviders);
    }

    private void seedMissingProviders() {
        try {
            String defaultProvider = normalize(aiProperties.getProvider());
            if (!SUPPORTED_PROVIDERS.contains(defaultProvider)) {
                defaultProvider = "stub";
            }
            boolean hasActive = repository.findByActiveTrue().isPresent();
            LocalDateTime now = LocalDateTime.now(clock);

            seedIfMissing("stub", "Stub (développement)", "stub", null, null, null, null,
                    true, !hasActive && "stub".equals(defaultProvider), now);
            seedIfMissing("ollama", "Ollama (local)",
                    environment.getProperty("spring.ai.ollama.chat.options.model", "qwen2.5-coder:7b"),
                    environment.getProperty("spring.ai.ollama.base-url", "http://localhost:11434"),
                    null, null, null,
                    "ollama".equals(defaultProvider)
                            || hasText(environment.getProperty("OLLAMA_BASE_URL")),
                    !hasActive && "ollama".equals(defaultProvider), now);

            String geminiKey = environment.getProperty("spring.ai.google.genai.api-key", "");
            String gcpProject = environment.getProperty("spring.ai.google.genai.project-id", "");
            String gcpLocation = environment.getProperty("spring.ai.google.genai.location", "global");
            seedIfMissing("gemini", "Google Gemini (GenAI / Vertex AI)",
                    environment.getProperty("spring.ai.google.genai.chat.options.model", "gemini-2.5-flash"),
                    null, geminiKey, gcpProject, gcpLocation,
                    hasText(geminiKey) || hasText(gcpProject) || "gemini".equals(defaultProvider),
                    !hasActive && "gemini".equals(defaultProvider), now);

            String openAiKey = environment.getProperty("spring.ai.openai.api-key", "");
            seedIfMissing("openai", "OpenAI",
                    environment.getProperty("spring.ai.openai.chat.options.model", "gpt-4o"),
                    null, openAiKey, null, null,
                    hasText(openAiKey) || "openai".equals(defaultProvider),
                    !hasActive && "openai".equals(defaultProvider), now);

            String anthropicKey = environment.getProperty("spring.ai.anthropic.api-key", "");
            seedIfMissing("anthropic", "Anthropic Claude",
                    environment.getProperty("spring.ai.anthropic.chat.options.model", "claude-sonnet-4-20250514"),
                    null, anthropicKey, null, null,
                    hasText(anthropicKey) || "anthropic".equals(defaultProvider),
                    !hasActive && "anthropic".equals(defaultProvider), now);

            String deepSeekKey = environment.getProperty("spring.ai.deepseek.api-key", "");
            seedIfMissing("deepseek", "DeepSeek",
                    environment.getProperty("spring.ai.deepseek.chat.options.model", "deepseek-chat"),
                    null, deepSeekKey, null, null,
                    hasText(deepSeekKey) || "deepseek".equals(defaultProvider),
                    !hasActive && "deepseek".equals(defaultProvider), now);

            activeCache.set(null);
            log.info("AI provider configuration synchronized (primary env provider: {})", defaultProvider);
        } catch (Exception e) {
            log.warn("Could not seed ai_provider_config (fallback to env properties): {}", e.getMessage());
        }
    }

    @Transactional(readOnly = true)
    public List<AiProviderConfigDto> listAll() {
        return repository.findAllByOrderByProviderAsc().stream()
                .map(this::toDto)
                .toList();
    }

    @Transactional(readOnly = true)
    public ResolvedProvider getActiveProvider() {
        ResolvedProvider cached = activeCache.get();
        if (cached != null) {
            return cached;
        }
        long generation = cacheGeneration.get();
        try {
            ResolvedProvider resolved = repository.findByActiveTrue()
                    .map(this::toResolved)
                    .orElseGet(this::fallbackFromEnvironment);
            // Une configuration lue avant un commit concurrent ne doit pas être remise en cache.
            if (generation == cacheGeneration.get()) {
                activeCache.set(resolved);
            }
            return resolved;
        } catch (Exception e) {
            log.debug("Falling back to env provider config: {}", e.getMessage());
            return fallbackFromEnvironment();
        }
    }

    @Transactional
    public AiProviderConfigDto update(String providerKey, AiProviderConfigUpdateRequest request, String updatedBy) {
        String key = normalize(providerKey);
        if (!SUPPORTED_PROVIDERS.contains(key)) {
            throw new CustomValidationException("Fournisseur IA inconnu : " + providerKey);
        }
        AiProviderConfig entity = repository.findById(key)
                .orElseThrow(() -> new CustomValidationException("Configuration introuvable pour : " + key));

        boolean urlChanged = !Objects.equals(entity.getBaseUrl(), trimToNull(request.getBaseUrl()));
        if (urlChanged && hasText(entity.getApiKeyEncrypted())
                && !hasText(request.getApiKey()) && !request.isClearApiKey()) {
            throw new CustomValidationException(
                    "L'URL change : ressaisissez la clé API pour qu'elle ne soit pas envoyée à une autre adresse.");
        }
        entity.setModel(request.getModel().trim());
        entity.setEnabled(request.isEnabled());
        entity.setBaseUrl(trimToNull(request.getBaseUrl()));
        entity.setProjectId(trimToNull(request.getProjectId()));
        entity.setLocation(trimToNull(request.getLocation()));
        if (request.isClearApiKey()) {
            entity.setApiKeyEncrypted(null);
        } else if (hasText(request.getApiKey())) {
            entity.setApiKeyEncrypted(cipher.encrypt(request.getApiKey()));
        }
        entity.setUpdatedAt(LocalDateTime.now(clock));
        entity.setUpdatedBy(updatedBy);

        AiProviderConfig saved = repository.save(entity);
        eventPublisher.publishEvent(new ProviderConfigChangedEvent(key));
        return toDto(saved);
    }

    @Transactional
    public AiProviderConfigDto activate(String providerKey, String updatedBy) {
        String key = normalize(providerKey);
        AiProviderConfig target = repository.findById(key)
                .orElseThrow(() -> new CustomValidationException("Fournisseur IA introuvable : " + providerKey));

        if (!isReady(target)) {
            throw new CustomValidationException(
                    "Le fournisseur « " + target.getDisplayName() + " » n'est pas configuré (clé API ou projet manquant).");
        }
        LocalDateTime now = LocalDateTime.now(clock);
        for (AiProviderConfig other : repository.findAll()) {
            if (other.isActive() && !other.getProvider().equals(key)) {
                other.setActive(false);
                other.setUpdatedAt(now);
                other.setUpdatedBy(updatedBy);
                repository.save(other);
            }
        }
        target.setEnabled(true);
        target.setActive(true);
        target.setUpdatedAt(now);
        target.setUpdatedBy(updatedBy);
        AiProviderConfig saved = repository.save(target);

        eventPublisher.publishEvent(new ProviderConfigChangedEvent(key));
        return toDto(saved);
    }

    @TransactionalEventListener(fallbackExecution = true)
    public void onConfigurationCommitted(ProviderConfigChangedEvent event) {
        cacheGeneration.incrementAndGet();
        activeCache.set(null);
        if (!event.remote()) {
            redis.publish(CHANNEL, instanceId + "|" + event.provider());
        }
    }

    @PostConstruct
    void listenToOtherInstances() {
        redis.subscribe(CHANNEL, message -> {
            String[] parts = message.split("\\|", 2);
            if (parts.length == 2 && !instanceId.equals(parts[0])) {
                eventPublisher.publishEvent(new ProviderConfigChangedEvent(parts[1], true));
            }
        });
    }

    private void seedIfMissing(String provider, String displayName, String model, String baseUrl,
                               String apiKey, String projectId, String location,
                               boolean enabled, boolean active, LocalDateTime now) {
        if (repository.existsById(provider)) {
            return;
        }
        AiProviderConfig config = new AiProviderConfig();
        config.setProvider(provider);
        config.setDisplayName(displayName);
        config.setModel(hasText(model) ? model.trim() : provider);
        config.setBaseUrl(trimToNull(baseUrl));
        config.setApiKeyEncrypted(hasText(apiKey) ? cipher.encrypt(apiKey) : null);
        config.setProjectId(trimToNull(projectId));
        config.setLocation(trimToNull(location));
        config.setEnabled(enabled);
        config.setActive(active);
        config.setUpdatedAt(now);
        config.setUpdatedBy("env-seed");
        repository.save(config);
    }

    private ResolvedProvider toResolved(AiProviderConfig c) {
        return new ResolvedProvider(
                c.getProvider(),
                c.getModel(),
                c.getBaseUrl(),
                cipher.decrypt(c.getApiKeyEncrypted()),
                c.getProjectId(),
                c.getLocation()
        );
    }

    private ResolvedProvider fallbackFromEnvironment() {
        String provider = normalize(aiProperties.getProvider());
        return new ResolvedProvider(
                SUPPORTED_PROVIDERS.contains(provider) ? provider : "stub",
                aiProperties.getModel(),
                environment.getProperty("spring.ai.ollama.base-url", "http://localhost:11434"),
                switch (provider) {
                    case "gemini" -> environment.getProperty("spring.ai.google.genai.api-key", "");
                    case "openai" -> environment.getProperty("spring.ai.openai.api-key", "");
                    case "anthropic" -> environment.getProperty("spring.ai.anthropic.api-key", "");
                    case "deepseek" -> environment.getProperty("spring.ai.deepseek.api-key", "");
                    default -> null;
                },
                environment.getProperty("spring.ai.google.genai.project-id", ""),
                environment.getProperty("spring.ai.google.genai.location", "global")
        );
    }

    private AiProviderConfigDto toDto(AiProviderConfig c) {
        String decrypted = null;
        try {
            decrypted = cipher.decrypt(c.getApiKeyEncrypted());
        } catch (Exception e) {
            log.warn("Could not decrypt masked preview for provider {}", c.getProvider());
        }
        return AiProviderConfigDto.builder()
                .provider(c.getProvider())
                .displayName(c.getDisplayName())
                .enabled(c.isEnabled())
                .active(c.isActive())
                .ready(isReady(c))
                .model(c.getModel())
                .baseUrl(c.getBaseUrl())
                .apiKeyConfigured(hasText(c.getApiKeyEncrypted()))
                .apiKeyMasked(AiSecretCipher.mask(decrypted))
                .projectId(c.getProjectId())
                .location(c.getLocation())
                .updatedAt(c.getUpdatedAt())
                .updatedBy(c.getUpdatedBy())
                .build();
    }

    private static boolean isReady(AiProviderConfig c) {
        return switch (c.getProvider()) {
            case "stub" -> true;
            case "ollama" -> hasText(c.getBaseUrl());
            case "gemini" -> hasText(c.getApiKeyEncrypted()) || hasText(c.getProjectId());
            case "openai", "anthropic", "deepseek" -> hasText(c.getApiKeyEncrypted());
            default -> false;
        };
    }

    private static String normalize(String provider) {
        return provider == null ? "stub" : provider.trim().toLowerCase(Locale.ROOT);
    }

    private static boolean hasText(String s) {
        return s != null && !s.isBlank();
    }

    private static String trimToNull(String s) {
        return hasText(s) ? s.trim() : null;
    }
}
