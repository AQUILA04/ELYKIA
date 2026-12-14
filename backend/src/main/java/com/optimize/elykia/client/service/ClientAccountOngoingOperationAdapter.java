package com.optimize.elykia.client.service;

import com.optimize.common.entities.enums.State;
import com.optimize.elykia.client.api.ClientOngoingOperationPort;
import com.optimize.elykia.client.entity.Account;
import com.optimize.elykia.client.repository.AccountRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Vérifie si le client détient un solde de compte non nul (RG-33).
 */
@Component
@RequiredArgsConstructor
public class ClientAccountOngoingOperationAdapter implements ClientOngoingOperationPort {

    private final AccountRepository accountRepository;

    @Override
    public List<String> describeOngoingOperations(Long clientId) {
        if (clientId == null) {
            return List.of();
        }
        List<String> ongoing = new java.util.ArrayList<>();
        for (Account account : accountRepository.findByClient_Id(clientId)) {
            if (!State.DELETED.equals(account.getState()) && account.getAccountBalance() > 0.0) {
                ongoing.add("Solde de compte non nul (" + Math.round(account.getAccountBalance()) + " F)");
            }
        }
        return ongoing;
    }
}
