package com.optimize.elykia.client.service;

import com.optimize.common.entities.enums.State;
import com.optimize.elykia.client.api.ClientOngoingOperationPort;
import com.optimize.elykia.client.entity.Account;
import com.optimize.elykia.client.repository.AccountRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Optional;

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
        Optional<Account> accountOpt = accountRepository.findFirstByClient_Id(clientId);
        if (accountOpt.isPresent()) {
            Account account = accountOpt.get();
            if (!State.DELETED.equals(account.getState())
                    && account.getAccountBalance() > 0.0) {
                return List.of("Solde de compte non nul (" + Math.round(account.getAccountBalance()) + " F)");
            }
        }
        return List.of();
    }
}
