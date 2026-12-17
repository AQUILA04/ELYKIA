package com.optimize.elykia.ai.application;

import com.optimize.elykia.ai.infrastructure.config.AiProperties;
import com.optimize.elykia.ai.infrastructure.persistence.AiConversationRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.ai.session.SessionService;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;

/**
 * Purge nocturne des conversations IA et sessions Spring AI expirées
 * selon {@code elykia.ai.conversation.retention-days}.
 */
@Component
@ConditionalOnProperty(name = "elykia.ai.enabled", havingValue = "true")
@RequiredArgsConstructor
@Slf4j
public class AiConversationRetentionJob {

    private final AiConversationRepository conversationRepository;
    private final ObjectProvider<SessionService> sessionServiceProvider;
    private final AiProperties aiProperties;
    private final Clock clock;

    @Scheduled(cron = "0 30 2 * * *", zone = "UTC")
    @SchedulerLock(name = "aiConversationRetentionJob", lockAtMostFor = "PT30M", lockAtLeastFor = "PT1M")
    @Transactional
    public void purgeExpired() {
        int retentionDays = aiProperties.getConversation().getRetentionDays();
        if (retentionDays <= 0) {
            return;
        }
        LocalDateTime cutoff = LocalDateTime.now(clock).minusDays(retentionDays);
        long deleted = conversationRepository.deleteByUpdatedAtBefore(cutoff);
        int deletedSessions = 0;
        SessionService sessionService = sessionServiceProvider.getIfAvailable();
        if (sessionService != null) {
            deletedSessions = sessionService.deleteExpiredSessions(Instant.now(clock));
        }
        if (deleted > 0 || deletedSessions > 0) {
            log.info("AI retention purge: {} conversations and {} expired sessions deleted (cutoff: {})",
                    deleted, deletedSessions, cutoff);
        }
    }
}
