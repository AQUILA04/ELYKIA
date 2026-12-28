package com.optimize.elykia.sale.application;

import com.optimize.common.entities.exception.ResourceNotFoundException;
import com.optimize.elykia.client.entity.Client;
import com.optimize.elykia.client.repository.ClientRepository;
import com.optimize.elykia.sale.domain.ClientReliquat;
import com.optimize.elykia.sale.infrastructure.persistence.ClientReliquatRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class ClientReliquatService {

    private final ClientReliquatRepository clientReliquatRepository;
    private final ClientRepository clientRepository;
    private CreditReliquatAutoSettlementService reliquatAutoSettlementService;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    public void setReliquatAutoSettlementService(
            @org.springframework.context.annotation.Lazy CreditReliquatAutoSettlementService reliquatAutoSettlementService) {
        this.reliquatAutoSettlementService = reliquatAutoSettlementService;
    }

    @Transactional
    public ClientReliquat addReliquat(Long clientId, Double amount, String mobileRecoveryId, LocalDate accountedDate) {
        assertPositiveAmount(amount);
        ClientReliquat reliquat = clientReliquatRepository.findByClientId(clientId).orElse(null);
        if (reliquat == null) {
            Client client = clientRepository.findById(clientId)
                    .orElseThrow(() -> new ResourceNotFoundException("Client not found"));
            reliquat = new ClientReliquat(client, 0.0);
        }
        reliquat.setTotalAmount(reliquat.getTotalAmount() + amount);
        reliquat.setLastRecoveryId(mobileRecoveryId);
        if (accountedDate != null) {
            reliquat.setLastAccountedDate(accountedDate);
        }
        ClientReliquat saved = clientReliquatRepository.save(reliquat);
        if (reliquatAutoSettlementService != null) {
            reliquatAutoSettlementService.settleCoveredCreditsForClient(clientId, true);
        }
        return saved;
    }

    @Transactional
    public ClientReliquat consumeReliquat(Long clientId, Double amount, String mobileRecoveryId, LocalDate accountedDate) {
        assertPositiveAmount(amount);
        ClientReliquat reliquat = clientReliquatRepository.findByClientId(clientId)
                .orElseThrow(() -> new ResourceNotFoundException("Reliquat not found for client"));
        if (reliquat.getTotalAmount() < amount) {
            log.warn("Tentative de consommer plus de reliquat ({}) que disponible ({}) pour le client {}", amount, reliquat.getTotalAmount(), clientId);
            amount = reliquat.getTotalAmount(); // On consomme tout ce qu'il reste
        }
        reliquat.setTotalAmount(reliquat.getTotalAmount() - amount);
        reliquat.setLastRecoveryId(mobileRecoveryId);
        if (accountedDate != null) {
            reliquat.setLastAccountedDate(accountedDate);
        }
        return clientReliquatRepository.save(reliquat);
    }

    private void assertPositiveAmount(Double amount) {
        if (amount == null || amount <= 0.0) {
            throw new com.optimize.common.entities.exception.ApplicationException(
                    "Le montant du reliquat doit être strictement positif.");
        }
    }

    @Transactional(readOnly = true)
    public Double getReliquatForClient(Long clientId) {
        return clientReliquatRepository.findByClientId(clientId)
                .map(ClientReliquat::getTotalAmount)
                .orElse(0.0);
    }

    @Transactional(readOnly = true)
    public List<ClientReliquat> findByCommercial(String commercialUsername) {
        if (commercialUsername == null || commercialUsername.isBlank()) {
            return List.of();
        }
        return clientReliquatRepository.findPositiveByCommercial(commercialUsername);
    }
}
