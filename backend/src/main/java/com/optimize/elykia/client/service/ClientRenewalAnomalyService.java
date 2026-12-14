package com.optimize.elykia.client.service;

import com.optimize.elykia.client.entity.Client;
import com.optimize.elykia.client.entity.ClientRenewalAnomaly;
import com.optimize.elykia.client.repository.ClientRenewalAnomalyRepository;
import jakarta.annotation.PreDestroy;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.Clock;
import java.time.LocalDateTime;

/**
 * Enregistre l'anomalie CH-05 A et branche le contournement de la garde tant que le marqueur est présent.
 */
@Service
@RequiredArgsConstructor
public class ClientRenewalAnomalyService {

    private final ClientRenewalAnomalyRepository anomalyRepository;
    private final Clock clock = Clock.systemUTC();

    @jakarta.annotation.PostConstruct
    void registerBypass() {
        DormantOperationBypass.register(this::allowWithMarker);
    }

    @PreDestroy
    void clearBypass() {
        DormantOperationBypass.register(null);
    }

    public boolean allowWithMarker(Client client) {
        String attemptId = LocalRenewalAttemptContext.get();
        if (client == null || client.getId() == null || !StringUtils.hasText(attemptId)) {
            return false;
        }
        ClientRenewalAnomaly row = new ClientRenewalAnomaly();
        row.setClientId(client.getId());
        row.setLocalRenewalAttemptId(attemptId.trim());
        row.setRecordedAt(LocalDateTime.now(clock));
        row.setClientStatus(client.getActivationStatus() != null ? client.getActivationStatus().name() : null);
        anomalyRepository.save(row);
        return true;
    }
}
