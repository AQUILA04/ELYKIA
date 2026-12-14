package com.optimize.elykia.client.service;

import com.optimize.common.entities.enums.State;
import com.optimize.elykia.client.config.EvictClientListCaches;
import com.optimize.elykia.client.dto.ClientLifecycleDtos;
import com.optimize.elykia.client.entity.Client;
import com.optimize.elykia.client.entity.ClientRolloverRun;
import com.optimize.elykia.client.entity.ClientValidationConfig;
import com.optimize.elykia.client.enumeration.ClientActivationStatus;
import com.optimize.elykia.client.enumeration.ClientChangeSource;
import com.optimize.elykia.client.enumeration.ClientType;
import com.optimize.elykia.client.repository.ClientRepository;
import com.optimize.elykia.client.repository.ClientRolloverRunRepository;
import com.optimize.elykia.client.repository.ClientValidationConfigRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.util.StringUtils;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * Passage idempotent à un nouveau cycle annuel (Module 3 — RG-12 à RG-17, CH-03=A, Q-07).
 * Tous les clients existants à l'état {@code ACTIVE} avant la date de coupure passent à {@code DORMANT}.
 * Les inscriptions espace client {@code PENDING} conservent leur état (RG-12).
 * Les clients déjà créés ou renouvelés depuis la date de coupure ne sont jamais touchés (RG-16).
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ClientRolloverService {

    private final ClientRepository clientRepository;
    private final ClientRolloverRunRepository rolloverRunRepository;
    private final ClientValidationConfigRepository configRepository;
    private final ClientHistoryService historyService;

    private static final int ROLLOVER_CHUNK = 200;

    private ClientOngoingOperationService ongoingOperationService;
    private TransactionTemplate rolloverChunks;
    private Clock clock = Clock.systemUTC();

    @Autowired(required = false)
    public void setOngoingOperationService(ClientOngoingOperationService ongoingOperationService) {
        this.ongoingOperationService = ongoingOperationService;
    }

    @Autowired(required = false)
    public void setRolloverTransactionTemplate(TransactionTemplate rolloverChunks) {
        this.rolloverChunks = rolloverChunks;
    }

    @Autowired(required = false)
    public void setClock(Clock clock) {
        if (clock != null) {
            this.clock = clock;
        }
    }

    public List<ClientRolloverRun> listRuns() {
        return rolloverRunRepository.findAllByOrderByExecutedAtDesc();
    }

    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    @EvictClientListCaches
    public ClientLifecycleDtos.RolloverResult executeRollover(ClientLifecycleDtos.RolloverRequest request) {
        ClientValidationConfig cfg = configRepository.findById(ClientValidationConfig.SINGLETON_ID)
                .orElseGet(ClientValidationConfig::new);

        LocalDate today = LocalDate.now(clock);
        int targetYear = (request != null && request.targetYear() != null)
                ? request.targetYear()
                : Math.max(cfg.getActiveCycleYear(), today.getYear());
        LocalDate cutoffDate = (request != null && request.cutoffDate() != null)
                ? request.cutoffDate()
                : LocalDate.of(targetYear, 1, 1);
        boolean excludePromoters = (request == null || request.excludePromoters() == null)
                || Boolean.TRUE.equals(request.excludePromoters());
        String note = request != null && StringUtils.hasText(request.note())
                ? request.note().trim()
                : "Passage au cycle " + targetYear;

        LocalDateTime cutoffBoundary = cutoffDate.atStartOfDay();
        LocalDateTime now = LocalDateTime.now(clock);
        String actor = resolveCurrentActor();

        List<Client> activeClients = clientRepository.findByActivationStatusAndStateNot(
                ClientActivationStatus.ACTIVE, State.DELETED);

        if (rolloverChunks == null) {
            long[] counts = applyActiveSlice(activeClients, excludePromoters, cutoffBoundary, actor, note, now);
            return persistRun(cfg, targetYear, cutoffDate, excludePromoters, counts[0], counts[1], now, actor, note);
        }

        TransactionTemplate chunk = new TransactionTemplate(rolloverChunks.getTransactionManager());
        chunk.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        long affected = 0;
        long remainingActive = 0;
        for (int offset = 0; offset < activeClients.size(); offset += ROLLOVER_CHUNK) {
            List<Client> slice = new ArrayList<>(activeClients.subList(
                    offset, Math.min(offset + ROLLOVER_CHUNK, activeClients.size())));
            long[] counts = chunk.execute(status ->
                    applyActiveSlice(slice, excludePromoters, cutoffBoundary, actor, note, now));
            affected += counts[0];
            remainingActive += counts[1];
        }
        long affectedTotal = affected;
        long remainingTotal = remainingActive;
        return chunk.execute(status -> persistRun(
                cfg, targetYear, cutoffDate, excludePromoters, affectedTotal, remainingTotal, now, actor, note));
    }

    private long[] applyActiveSlice(
            List<Client> activeClients,
            boolean excludePromoters,
            LocalDateTime cutoffBoundary,
            String actor,
            String note,
            LocalDateTime now) {
        long affected = 0;
        long remainingActive = 0;
        for (Client client : activeClients) {
            if (excludePromoters && ClientType.PROMOTER.equals(client.getClientType())) {
                remainingActive++;
                continue;
            }
            LocalDateTime effectiveCreation = client.getCapturedAt() != null
                    ? client.getCapturedAt()
                    : client.getCreatedDate();
            boolean createdOnOrAfterCutoff = effectiveCreation != null && !effectiveCreation.isBefore(cutoffBoundary);
            boolean renewedOnOrAfterCutoff = client.getLastRenewedAt() != null
                    && !client.getLastRenewedAt().isBefore(cutoffBoundary);

            if (createdOnOrAfterCutoff || renewedOnOrAfterCutoff) {
                remainingActive++;
                continue;
            }

            client.setActivationStatus(ClientActivationStatus.DORMANT);
            clientRepository.save(client);
            historyService.recordStatusChange(
                    client.getId(),
                    ClientActivationStatus.ACTIVE,
                    ClientActivationStatus.DORMANT,
                    actor,
                    ClientChangeSource.AUTOMATIC,
                    note,
                    now);
            affected++;
        }
        return new long[]{affected, remainingActive};
    }

    private ClientLifecycleDtos.RolloverResult persistRun(
            ClientValidationConfig cfg,
            int targetYear,
            LocalDate cutoffDate,
            boolean excludePromoters,
            long affected,
            long remainingActive,
            LocalDateTime now,
            String actor,
            String note) {
        cfg.setId(ClientValidationConfig.SINGLETON_ID);
        cfg.setActiveCycleYear(targetYear);
        cfg.setUpdatedAt(now);
        cfg.setUpdatedBy(actor);
        configRepository.save(cfg);

        ClientRolloverRun run = new ClientRolloverRun();
        run.setTargetYear(targetYear);
        run.setCutoffDate(cutoffDate);
        run.setExcludePromoters(excludePromoters);
        run.setAffectedCount(affected);
        run.setExecutedAt(now);
        run.setExecutedBy(actor);
        run.setNote(note);
        ClientRolloverRun savedRun = rolloverRunRepository.save(run);

        long pendingKept = clientRepository.countByActivationStatusAndStateNot(
                ClientActivationStatus.PENDING, State.DELETED);

        return new ClientLifecycleDtos.RolloverResult(
                savedRun.getId(),
                targetYear,
                cutoffDate,
                excludePromoters,
                affected,
                remainingActive,
                pendingKept,
                now,
                actor);
    }

    /**
     * Archive un client dormant spécifique après contrôle RG-33 (aucun crédit, tontine, commande ni solde en cours).
     */
    @Transactional
    @EvictClientListCaches
    public void archiveClient(Long clientId, String reason) {
        Client client = clientRepository.findById(clientId)
                .orElseThrow(() -> new com.optimize.common.entities.exception.ResourceNotFoundException(
                        "Client introuvable : " + clientId));
        if (!client.isActivationDormant()) {
            throw new com.optimize.common.entities.exception.CustomValidationException(
                    "Seul un client à l'état DORMANT peut être archivé.");
        }
        List<String> blockers = archiveBlockers(clientId);
        if (!blockers.isEmpty()) {
            throw new com.optimize.common.entities.exception.CustomValidationException(
                    "Archivage impossible (RG-33) : le client a des opérations en cours — "
                            + String.join(", ", blockers));
        }
        LocalDateTime now = LocalDateTime.now(clock);
        String actor = resolveCurrentActor();
        client.setActivationStatus(ClientActivationStatus.ARCHIVED);
        clientRepository.save(client);
        historyService.recordStatusChange(
                client.getId(),
                ClientActivationStatus.DORMANT,
                ClientActivationStatus.ARCHIVED,
                actor,
                ClientChangeSource.WEB,
                StringUtils.hasText(reason) ? reason.trim() : "Archivage manuel de client dormant",
                now);
    }

    /**
     * Archivage manuel en lot des clients dormants sans opération en cours (CH-08 A, RG-33).
     */
    @Transactional
    @EvictClientListCaches
    public ClientLifecycleDtos.ArchiveBatchResult archiveDormants(String reason) {
        List<Client> dormants = clientRepository.findByActivationStatusAndStateNot(
                ClientActivationStatus.DORMANT, State.DELETED);
        LocalDateTime now = LocalDateTime.now(clock);
        String actor = resolveCurrentActor();
        String effectiveReason = StringUtils.hasText(reason)
                ? reason.trim()
                : "Archivage manuel des clients dormants sans opération en cours";

        long archived = 0;
        long skipped = 0;
        for (Client client : dormants) {
            List<String> blockers = archiveBlockers(client.getId());
            if (!blockers.isEmpty()) {
                skipped++;
                continue;
            }
            client.setActivationStatus(ClientActivationStatus.ARCHIVED);
            clientRepository.save(client);
            historyService.recordStatusChange(
                    client.getId(),
                    ClientActivationStatus.DORMANT,
                    ClientActivationStatus.ARCHIVED,
                    actor,
                    ClientChangeSource.WEB,
                    effectiveReason,
                    now);
            archived++;
        }
        return new ClientLifecycleDtos.ArchiveBatchResult(archived, skipped, now, actor);
    }

    private List<String> archiveBlockers(Long clientId) {
        if (ongoingOperationService == null) {
            throw new IllegalStateException("Contrôle des opérations en cours indisponible (RG-33).");
        }
        return ongoingOperationService.describeAll(clientId);
    }

    private static String resolveCurrentActor() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        return auth != null && StringUtils.hasText(auth.getName()) ? auth.getName() : "System";
    }
}
