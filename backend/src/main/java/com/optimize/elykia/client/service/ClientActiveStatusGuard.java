package com.optimize.elykia.client.service;

import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.common.entities.exception.ResourceNotFoundException;
import com.optimize.elykia.client.entity.Client;
import com.optimize.elykia.client.repository.ClientRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Garde serveur centralisé RG-31 : vérifie qu'un client est {@code ACTIVE} avant toute nouvelle opération.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ClientActiveStatusGuard {

    private final ClientRepository clientRepository;

    public Client requireActiveById(Long clientId) {
        if (clientId == null) {
            throw new CustomValidationException("Le client est obligatoire pour cette opération.");
        }
        Client client = clientRepository.findById(clientId)
                .orElseThrow(() -> new ResourceNotFoundException("Client introuvable : " + clientId));
        client.requireActiveForNewOperation();
        return client;
    }

    public void requireActive(Client client) {
        if (client == null) {
            throw new CustomValidationException("Le client est obligatoire pour cette opération.");
        }
        client.requireActiveForNewOperation();
    }
}
