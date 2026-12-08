package com.optimize.elykia.customer.application;

import com.optimize.elykia.tontine.api.TontineSelfServiceClientPort;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** Résout le client final connecté pour les écrans libre-service tontine. */
@Component
@RequiredArgsConstructor
class CustomerTontineSelfServiceClientAdapter implements TontineSelfServiceClientPort {

    private final CustomerContextService contextService;

    @Override
    public Long currentClientId() {
        return contextService.resolveClientId(contextService.currentUsername());
    }
}
