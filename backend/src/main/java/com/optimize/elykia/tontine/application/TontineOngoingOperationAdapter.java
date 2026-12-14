package com.optimize.elykia.tontine.application;

import com.optimize.common.entities.enums.State;
import com.optimize.elykia.client.api.ClientOngoingOperationPort;
import com.optimize.elykia.tontine.domain.TontineMember;
import com.optimize.elykia.tontine.domain.TontineMemberDeliveryStatus;
import com.optimize.elykia.tontine.infrastructure.persistence.TontineMemberRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Adaptateur SPI {@link ClientOngoingOperationPort} côté module Tontine :
 * détecte les participations tontine non encore livrées ou soldées (RG-33).
 */
@Component
@RequiredArgsConstructor
public class TontineOngoingOperationAdapter implements ClientOngoingOperationPort {

    private final TontineMemberRepository memberRepository;

    @Override
    public List<String> describeOngoingOperations(Long clientId) {
        if (clientId == null) {
            return List.of();
        }
        List<TontineMember> members = memberRepository
                .findByClient_IdAndStateOrderByRegistrationDateDesc(clientId, State.ENABLED);
        long openParticipations = members.stream()
                .filter(m -> m.getDeliveryStatus() != TontineMemberDeliveryStatus.DELIVERED
                        && m.getDeliveryStatus() != TontineMemberDeliveryStatus.SETTLED_NO_DELIVERY)
                .count();
        if (openParticipations > 0) {
            return List.of(openParticipations + " participation(s) tontine en cours");
        }
        return List.of();
    }
}
