package com.optimize.elykia.client.service;

import com.optimize.common.entities.enums.State;
import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.common.entities.exception.ResourceNotFoundException;
import com.optimize.common.securities.models.User;
import com.optimize.common.securities.security.agency.AgencyContext;
import com.optimize.elykia.client.dto.ClientRespDto;
import com.optimize.elykia.client.dto.ClientSecretaryVerificationHistoryDto;
import com.optimize.elykia.client.entity.Client;
import com.optimize.elykia.client.entity.ClientSecretaryVerificationHistory;
import com.optimize.elykia.client.enumeration.ClientActivationStatus;
import com.optimize.elykia.client.enumeration.ClientChangeSource;
import com.optimize.elykia.client.enumeration.SecretaryVerificationStatus;
import com.optimize.elykia.client.repository.ClientRepository;
import com.optimize.elykia.client.repository.ClientSecretaryVerificationHistoryRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;

/**
 * File et décisions de vérification secrétaire des nouveaux clients.
 * Tout acte est ouvert au secrétaire ainsi qu'au gestionnaire, admin et super-admin
 * via la même permission {@code ROLE_VERIFY_CLIENT}.
 */
@Service
@RequiredArgsConstructor
public class ClientSecretaryVerificationService {

    private final ClientRepository clientRepository;
    private final ClientService clientService;
    private final Clock clock;
    private final ClientHistoryService historyService;
    private final ClientValidationRulesService validationRulesService;
    private final ClientSecretaryVerificationHistoryRepository verificationHistoryRepository;

    @Transactional(readOnly = true)
    public Page<ClientRespDto> list(SecretaryVerificationStatus status, String search, Pageable pageable) {
        Long agencyId = AgencyContext.getCurrentAgencyId();
        SecretaryVerificationStatus effectiveStatus = status != null ? status : SecretaryVerificationStatus.PENDING;
        String term = StringUtils.hasText(search) ? search.trim() : null;
        return clientRepository.findForSecretaryVerification(agencyId, effectiveStatus, term, pageable)
                .map(ClientRespDto::fromClient);
    }

    @Transactional(readOnly = true)
    public long countPending() {
        Long agencyId = AgencyContext.getCurrentAgencyId();
        return clientRepository.countByAgencyIdAndSecretaryVerificationStatusAndStateNot(
                agencyId, SecretaryVerificationStatus.PENDING, State.DELETED);
    }

    @Transactional(readOnly = true)
    public List<ClientSecretaryVerificationHistoryDto> history(Long clientId) {
        requireClientInAgency(clientId);
        return verificationHistoryRepository.findByClientIdOrderByChangedAtDescIdDesc(clientId).stream()
                .map(ClientSecretaryVerificationHistoryDto::from)
                .toList();
    }

    @Transactional
    public ClientRespDto verify(User actor, Long clientId, String note) {
        Client client = requireClientInAgency(clientId);
        if (SecretaryVerificationStatus.REJECTED.equals(client.getSecretaryVerificationStatus())) {
            throw new CustomValidationException(
                    "Ce dossier a été rejeté : utilisez la revue pour le rouvrir ou l'accepter.");
        }
        if (SecretaryVerificationStatus.VERIFIED.equals(client.getSecretaryVerificationStatus())
                && client.isActivationActive()) {
            return ClientRespDto.fromClient(client);
        }

        LocalDateTime now = LocalDateTime.now(clock);
        String actorUsername = requireActor(actor);
        SecretaryVerificationStatus previous = currentStatus(client);
        String trimmedNote = StringUtils.hasText(note) ? note.trim() : null;

        activateIfPending(client, actorUsername, now);
        client.setSecretaryVerificationStatus(SecretaryVerificationStatus.VERIFIED);
        client.setSecretaryVerifiedAt(now);
        client.setSecretaryVerifiedBy(actorUsername);
        client.setSecretaryVerificationNote(trimmedNote);

        Client saved = clientRepository.saveAndFlush(client);
        recordHistory(saved.getId(), actorUsername, now, previous, SecretaryVerificationStatus.VERIFIED, trimmedNote);
        clientService.evictClientListCaches();
        return ClientRespDto.fromClient(saved);
    }

    @Transactional
    public ClientRespDto reject(User actor, Long clientId, String reason) {
        if (!StringUtils.hasText(reason)) {
            throw new CustomValidationException("Un motif est obligatoire pour rejeter la vérification d'un client.");
        }
        Client client = requireClientInAgency(clientId);
        LocalDateTime now = LocalDateTime.now(clock);
        String actorUsername = requireActor(actor);
        String trimmedReason = reason.trim();
        SecretaryVerificationStatus previous = currentStatus(client);

        client.setSecretaryVerificationStatus(SecretaryVerificationStatus.REJECTED);
        client.setSecretaryVerifiedAt(now);
        client.setSecretaryVerifiedBy(actorUsername);
        client.setSecretaryVerificationNote(trimmedReason);

        Client saved = clientRepository.saveAndFlush(client);
        recordHistory(saved.getId(), actorUsername, now, previous, SecretaryVerificationStatus.REJECTED, trimmedReason);
        clientService.evictClientListCaches();
        return ClientRespDto.fromClient(saved);
    }

    @Transactional
    public ClientRespDto review(User actor, Long clientId, SecretaryVerificationStatus outcome, String reason) {
        if (!StringUtils.hasText(reason)) {
            throw new CustomValidationException("Un motif est obligatoire pour revoir un dossier rejeté.");
        }
        if (outcome != SecretaryVerificationStatus.PENDING && outcome != SecretaryVerificationStatus.VERIFIED) {
            throw new CustomValidationException("La revue ne peut que rouvrir le dossier ou l'accepter.");
        }
        Client client = requireClientInAgency(clientId);
        if (!SecretaryVerificationStatus.REJECTED.equals(client.getSecretaryVerificationStatus())) {
            throw new CustomValidationException("Seul un dossier rejeté peut être revu.");
        }

        LocalDateTime now = LocalDateTime.now(clock);
        String actorUsername = requireActor(actor);
        String trimmedReason = reason.trim();
        SecretaryVerificationStatus previous = currentStatus(client);

        if (outcome == SecretaryVerificationStatus.VERIFIED) {
            activateIfPending(client, actorUsername, now);
            client.setSecretaryVerifiedAt(now);
            client.setSecretaryVerifiedBy(actorUsername);
        }
        client.setSecretaryVerificationStatus(outcome);
        client.setSecretaryVerificationNote(trimmedReason);

        Client saved = clientRepository.saveAndFlush(client);
        recordHistory(saved.getId(), actorUsername, now, previous, outcome, trimmedReason);
        clientService.evictClientListCaches();
        return ClientRespDto.fromClient(saved);
    }

    private void activateIfPending(Client client, String actorUsername, LocalDateTime now) {
        if (!client.isActivationPending()) {
            return;
        }
        validationRulesService.validateForRegistrationActivation(client);
        ClientActivationStatus previous = client.getActivationStatus();
        client.setActivationStatus(ClientActivationStatus.ACTIVE);
        if (client.getActiveCycleYear() == null) {
            client.setActiveCycleYear(validationRulesService.getOrDefaultConfig().getActiveCycleYear());
        }
        historyService.recordStatusChange(
                client.getId(),
                previous,
                ClientActivationStatus.ACTIVE,
                actorUsername,
                ClientChangeSource.WEB,
                "Activation simultanée à la vérification secrétaire",
                now);
    }

    private void recordHistory(
            Long clientId,
            String actor,
            LocalDateTime now,
            SecretaryVerificationStatus previous,
            SecretaryVerificationStatus next,
            String reason) {
        ClientSecretaryVerificationHistory row = new ClientSecretaryVerificationHistory();
        row.setClientId(clientId);
        row.setActor(actor);
        row.setChangedAt(now);
        row.setPreviousStatus(previous);
        row.setNewStatus(next);
        row.setReason(reason);
        verificationHistoryRepository.save(row);
    }

    private Client requireClientInAgency(Long clientId) {
        Client client = clientRepository.findById(clientId)
                .orElseThrow(() -> new ResourceNotFoundException("Client introuvable."));
        Long currentAgencyId = AgencyContext.getCurrentAgencyId();
        if (currentAgencyId != null && !Objects.equals(currentAgencyId, client.getAgencyId())) {
            throw new ResourceNotFoundException("Client introuvable dans cette agence.");
        }
        return client;
    }

    private static SecretaryVerificationStatus currentStatus(Client client) {
        return client.getSecretaryVerificationStatus() != null
                ? client.getSecretaryVerificationStatus()
                : SecretaryVerificationStatus.NOT_REQUIRED;
    }

    private static String requireActor(User actor) {
        if (actor == null || !StringUtils.hasText(actor.getUsername())) {
            throw new CustomValidationException("L'auteur de la vérification est obligatoire.");
        }
        return actor.getUsername();
    }
}
