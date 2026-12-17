package com.optimize.elykia.ai.infrastructure.persistence;

import com.optimize.elykia.ai.domain.AiConversation;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

public interface AiConversationRepository extends JpaRepository<AiConversation, UUID> {

    List<AiConversation> findByUserIdOrderByUpdatedAtDesc(Long userId);

    long deleteByUpdatedAtBefore(LocalDateTime cutoff);
}
