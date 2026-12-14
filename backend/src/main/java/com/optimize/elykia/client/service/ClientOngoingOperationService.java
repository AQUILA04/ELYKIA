package com.optimize.elykia.client.service;

import com.optimize.elykia.client.api.ClientOngoingOperationPort;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;

/**
 * Agrégateur sans cycle Modulith des opérations en cours d'un client (RG-33, RG-35).
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ClientOngoingOperationService {

    private final List<ClientOngoingOperationPort> ports;

    public List<String> describeAll(Long clientId) {
        if (clientId == null || ports == null || ports.isEmpty()) {
            return List.of();
        }
        List<String> results = new ArrayList<>();
        for (ClientOngoingOperationPort port : ports) {
            List<String> found = port.describeOngoingOperations(clientId);
            if (found != null && !found.isEmpty()) {
                results.addAll(found);
            }
        }
        return results;
    }

    public boolean hasOngoingOperations(Long clientId) {
        return !describeAll(clientId).isEmpty();
    }
}
