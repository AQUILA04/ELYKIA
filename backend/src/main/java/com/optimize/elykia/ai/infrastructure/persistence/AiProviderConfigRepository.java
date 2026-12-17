package com.optimize.elykia.ai.infrastructure.persistence;

import com.optimize.elykia.ai.domain.AiProviderConfig;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface AiProviderConfigRepository extends JpaRepository<AiProviderConfig, String> {

    Optional<AiProviderConfig> findByActiveTrue();

    List<AiProviderConfig> findAllByOrderByProviderAsc();
}
