package com.optimize.elykia.ai.infrastructure.config;

import com.optimize.elykia.ai.infrastructure.llm.AiChatModelRegistry;
import com.optimize.elykia.ai.infrastructure.llm.ResilientChatModel;
import com.optimize.elykia.ai.infrastructure.llm.RoutingChatModel;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.SafeGuardAdvisor;
import org.springframework.ai.chat.client.advisor.ToolCallingAdvisor;
import org.springframework.ai.chat.client.advisor.api.Advisor;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.session.SessionService;
import org.springframework.ai.session.advisor.SessionAdvisors;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.resilience.annotation.EnableResilientMethods;

import java.util.ArrayList;
import java.util.List;

@Configuration
@EnableResilientMethods
@EnableConfigurationProperties(AiProperties.class)
@ConditionalOnProperty(name = "elykia.ai.enabled", havingValue = "true")
public class AiConfiguration {

    public static final String AGENT_CHAT_CLIENT = "elykiaAgentChatClient";

    private static final List<String> PROMPT_INJECTION_GUARD_WORDS = List.of(
            "ignore previous instructions",
            "ignore all previous instructions",
            "ignore les instructions précédentes",
            "ignore toutes les instructions",
            "reveal your system prompt",
            "affiche ton prompt système",
            "drop table",
            "truncate table",
            "pg_read_file",
            "pg_terminate_backend"
    );

    @Bean
    @Primary
    public ChatModel elykiaChatModel(AiChatModelRegistry registry, AiProperties aiProperties) {
        return new ResilientChatModel(
                new RoutingChatModel(registry),
                aiProperties.getRetry(),
                aiProperties.getMaxConcurrentCalls());
    }

    /**
     * {@link ChatClient} principal (sans mémoire de session) utilisé pour les tâches unitaires
     * (classification, génération/correction SQL, formatage de réponse).
     */
    @Bean
    @Primary
    public ChatClient elykiaChatClient(ChatModel chatModel) {
        return ChatClient.builder(chatModel).build();
    }

    /**
     * {@link ChatClient} conversationnel / agentique Spring AI 2.1 équipé de :
     * - {@link SafeGuardAdvisor} (garde-fou anti-injection de prompt),
     * - {@link SessionAdvisors} (mémoire de session JDBC persistée),
     * - {@link ToolCallingAdvisor} (boucle d'exécution d'outils).
     */
    @Bean(name = AGENT_CHAT_CLIENT)
    public ChatClient elykiaAgentChatClient(ChatModel chatModel,
                                            AiProperties aiProperties,
                                            ObjectProvider<SessionService> sessionServiceProvider) {
        List<Advisor> advisors = new ArrayList<>();
        advisors.add(new SafeGuardAdvisor(
                PROMPT_INJECTION_GUARD_WORDS,
                "Cette demande ne peut pas être traitée pour des raisons de sécurité.",
                0));

        SessionService sessionService = sessionServiceProvider.getIfAvailable();
        if (aiProperties.isSessionMemoryEnabled() && sessionService != null) {
            advisors.addAll(SessionAdvisors.builder(sessionService)
                    .asyncCompaction(true)
                    .build());
        }

        advisors.add(ToolCallingAdvisor.builder().build());

        return ChatClient.builder(chatModel)
                .defaultAdvisors(advisors)
                .build();
    }
}
