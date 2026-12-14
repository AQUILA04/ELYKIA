package com.optimize.elykia.client.service;

import com.optimize.common.entities.exception.ResourceNotFoundException;
import com.optimize.elykia.client.dto.ClientLifecycleDtos;
import com.optimize.elykia.client.entity.Client;
import com.optimize.elykia.client.entity.ClientFieldChangeHistory;
import com.optimize.elykia.client.entity.ClientStatusHistory;
import com.optimize.elykia.client.enumeration.ClientActivationStatus;
import com.optimize.elykia.client.enumeration.ClientChangeSource;
import com.optimize.elykia.client.repository.ClientFieldChangeHistoryRepository;
import com.optimize.elykia.client.repository.ClientRepository;
import com.optimize.elykia.client.repository.ClientStatusHistoryRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Traçabilité complète des changements d'état (RG-06) et de champs (RG-07) d'une fiche client.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ClientHistoryService {

    private final ClientStatusHistoryRepository statusHistoryRepository;
    private final ClientFieldChangeHistoryRepository fieldChangeHistoryRepository;
    private final ClientRepository clientRepository;

    private Clock clock = Clock.systemUTC();

    @Autowired(required = false)
    public void setClock(Clock clock) {
        if (clock != null) {
            this.clock = clock;
        }
    }

    @Transactional
    public void recordStatusChange(
            Long clientId,
            ClientActivationStatus previousStatus,
            ClientActivationStatus newStatus,
            String actor,
            ClientChangeSource source,
            String reason,
            LocalDateTime capturedAt) {
        if (clientId == null || newStatus == null) {
            return;
        }
        ClientStatusHistory entry = new ClientStatusHistory();
        entry.setClientId(clientId);
        entry.setPreviousStatus(previousStatus);
        entry.setNewStatus(newStatus);
        entry.setChangedAt(LocalDateTime.now(clock));
        entry.setChangedBy(StringUtils.hasText(actor) ? actor : "System");
        entry.setSource(source != null ? source : ClientChangeSource.WEB);
        entry.setReason(reason);
        entry.setCapturedAt(capturedAt);
        statusHistoryRepository.save(entry);
    }

    @Transactional
    public void recordFieldChanges(
            Long clientId,
            String renewalBatchId,
            Map<String, String[]> diffs,
            LocalDateTime capturedAt,
            String actor,
            ClientChangeSource source) {
        if (clientId == null || diffs == null || diffs.isEmpty()) {
            return;
        }
        LocalDateTime now = LocalDateTime.now(clock);
        String effectiveActor = StringUtils.hasText(actor) ? actor : "System";
        ClientChangeSource effectiveSource = source != null ? source : ClientChangeSource.WEB;

        for (Map.Entry<String, String[]> e : diffs.entrySet()) {
            String oldVal = e.getValue()[0];
            String newVal = e.getValue()[1];
            if (Objects.equals(oldVal, newVal)) {
                continue;
            }
            ClientFieldChangeHistory row = new ClientFieldChangeHistory();
            row.setClientId(clientId);
            row.setRenewalBatchId(renewalBatchId);
            row.setFieldName(e.getKey());
            row.setOldValue(oldVal);
            row.setNewValue(newVal);
            row.setCapturedAt(capturedAt);
            row.setChangedAt(now);
            row.setChangedBy(effectiveActor);
            row.setSource(effectiveSource);
            fieldChangeHistoryRepository.save(row);
        }
    }

    public ClientLifecycleDtos.ClientHistoryResponse getHistory(Long clientId) {
        Client client = clientRepository.findById(clientId)
                .orElseThrow(() -> new ResourceNotFoundException("Client introuvable : " + clientId));
        assertHistoryVisible(client);
        List<ClientLifecycleDtos.StatusHistoryItem> statuses = statusHistoryRepository
                .findByClientIdOrderByChangedAtDesc(clientId)
                .stream()
                .map(ClientLifecycleDtos.StatusHistoryItem::from)
                .toList();
        List<ClientLifecycleDtos.FieldChangeItem> fields = fieldChangeHistoryRepository
                .findByClientIdOrderByChangedAtDesc(clientId)
                .stream()
                .map(ClientLifecycleDtos.FieldChangeItem::from)
                .toList();
        return new ClientLifecycleDtos.ClientHistoryResponse(
                client.getId(),
                client.getActivationStatus(),
                client.getActiveCycleYear(),
                client.getCapturedAt(),
                client.getLastRenewedAt(),
                client.getLastRenewedBy(),
                statuses,
                fields);
    }

    private static void assertHistoryVisible(Client client) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated()) {
            throw new ResourceNotFoundException("Client introuvable : " + client.getId());
        }
        boolean privileged = false;
        if (auth.getAuthorities() != null) {
            for (GrantedAuthority authority : auth.getAuthorities()) {
                String role = authority.getAuthority();
                if ("ROLE_ADMIN".equals(role)
                        || "ROLE_GESTIONNAIRE".equals(role)
                        || "ROLE_CLIENT_VALIDATION_SETTINGS".equals(role)
                        || "ROLE_CLIENT_ARCHIVE_DORMANT".equals(role)) {
                    privileged = true;
                    break;
                }
            }
        }
        if (privileged) {
            return;
        }
        String username = auth.getName();
        boolean assigned = StringUtils.hasText(username)
                && (username.equalsIgnoreCase(client.getCollector())
                || username.equalsIgnoreCase(client.getTontineCollector())
                || username.equalsIgnoreCase(client.getRecoveryCollector()));
        if (!assigned) {
            throw new ResourceNotFoundException("Client introuvable : " + client.getId());
        }
    }
}
