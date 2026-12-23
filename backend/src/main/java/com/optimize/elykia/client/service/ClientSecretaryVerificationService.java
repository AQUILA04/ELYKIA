package com.optimize.elykia.client.service;

import com.optimize.common.entities.enums.State;
import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.common.entities.exception.ResourceNotFoundException;
import com.optimize.common.securities.models.User;
import com.optimize.common.securities.security.agency.AgencyContext;
import com.optimize.elykia.client.dto.ClientRespDto;
import com.optimize.elykia.client.entity.Client;
import com.optimize.elykia.client.enumeration.ClientActivationStatus;
import com.optimize.elykia.client.enumeration.ClientChangeSource;
import com.optimize.elykia.client.enumeration.SecretaryVerificationStatus;
import com.optimize.elykia.client.repository.ClientRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.Clock;
import java.time.LocalDateTime;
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

    private ClientHistoryService historyService;
    private ClientValidationRulesService validationRulesService;

    @Autowired(required = false)
    public void setHistoryService(ClientHistoryService historyService) {
        this.historyService = historyService;
    }

    @Autowired(required = false)
    public void setValidationRulesService(ClientValidationRulesService validationRulesService) {
        this.validationRulesService = validationRulesService;
    }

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

    @Transactional
    public ClientRespDto verify(User actor, Long clientId, String note) {
        Client client = requireClientInAgency(clientId);
        if (SecretaryVerificationStatus.VERIFIED.equals(client.getSecretaryVerificationStatus())
                && client.isActivationActive()) {
            return ClientRespDto.fromClient(client);
        }

        LocalDateTime now = LocalDateTime.now(clock);
        String actorUsername = actor != null ? actor.getUsername() : "system";

        client.setSecretaryVerificationStatus(SecretaryVerificationStatus.VERIFIED);
        client.setSecretaryVerifiedAt(now);
        client.setSecretaryVerifiedBy(actorUsername);
        client.setSecretaryVerificationNote(StringUtils.hasText(note) ? note.trim() : null);

        // Inscription espace client : vérification et activation (PENDING -> ACTIVE) dans le même acte.
        if (client.isActivationPending()) {
            ClientActivationStatus previous = client.getActivationStatus();
            client.setActivationStatus(ClientActivationStatus.ACTIVE);
            if (validationRulesService != null && client.getActiveCycleYear() == null) {
                client.setActiveCycleYear(validationRulesService.getOrDefaultConfig().getActiveCycleYear());
            }
            if (historyService != null) {
                historyService.recordStatusChange(
                        client.getId(),
                        previous,
                        ClientActivationStatus.ACTIVE,
                        actorUsername,
                        ClientChangeSource.WEB,
                        "Activation simultanée à la vérification secrétaire",
                        now);
            }
        }

        Client saved = clientRepository.saveAndFlush(client);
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
        String actorUsername = actor != null ? actor.getUsername() : "system";
        String trimmedReason = reason.trim();

        client.setSecretaryVerificationStatus(SecretaryVerificationStatus.REJECTED);
        client.setSecretaryVerifiedAt(now);
        client.setSecretaryVerifiedBy(actorUsername);
        client.setSecretaryVerificationNote(trimmedReason);

        Client saved = clientRepository.saveAndFlush(client);
        clientService.evictClientListCaches();
        return ClientRespDto.fromClient(saved);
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
}
