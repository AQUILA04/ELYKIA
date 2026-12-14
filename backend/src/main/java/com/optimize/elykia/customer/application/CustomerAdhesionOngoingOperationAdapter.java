package com.optimize.elykia.customer.application;

import com.optimize.common.entities.enums.State;
import com.optimize.elykia.client.api.ClientOngoingOperationPort;
import com.optimize.elykia.customer.domain.ClientAdhesion;
import com.optimize.elykia.customer.infrastructure.persistence.ClientAdhesionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * Solde d'adhésion non nul : bloque l'archivage (RG-33).
 */
@Component
@RequiredArgsConstructor
public class CustomerAdhesionOngoingOperationAdapter implements ClientOngoingOperationPort {

    private final ClientAdhesionRepository adhesionRepository;

    @Override
    public List<String> describeOngoingOperations(Long clientId) {
        if (clientId == null) {
            return List.of();
        }
        List<String> ongoing = new ArrayList<>();
        for (ClientAdhesion adhesion : adhesionRepository.findByClient_IdAndStateOrderByAdhesionTypeAsc(
                clientId, State.ENABLED)) {
            if (adhesion.getBalance() > 0.0) {
                ongoing.add("Solde d'adhésion " + adhesion.getAdhesionType() + " non nul ("
                        + Math.round(adhesion.getBalance()) + " F)");
            }
        }
        return ongoing;
    }
}
