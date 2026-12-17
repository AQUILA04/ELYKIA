package com.optimize.elykia.core.service.util;

import com.optimize.common.entities.service.GenericService;
import com.optimize.elykia.client.entity.Client;
import com.optimize.elykia.core.entity.ClientAccountMovement;
import com.optimize.elykia.core.entity.tontine.TontineDelivery;
import com.optimize.elykia.core.repository.ClientAccountMovementRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;

@Service
@Transactional
public class ClientAccountService extends GenericService<ClientAccountMovement, Long> {

    public ClientAccountService(ClientAccountMovementRepository repository) {
        super(repository);
    }

    public void recordMovement(Client client, Double amount, String movementType, TontineDelivery tontineDelivery) {
        ClientAccountMovement movement = new ClientAccountMovement();
        movement.setClient(client);
        movement.setAmount(amount);
        movement.setMovementType(movementType);
        movement.setCreationDate(LocalDate.now());
        movement.setTontineDelivery(tontineDelivery);
        create(movement);
    }

    /**
     * Mouvement sans livraison liée. La colonne {@code tontine_delivery_id} est unique :
     * le versement de reliquat occupe déjà ce lien, le retrait ne peut pas le reprendre.
     */
    public ClientAccountMovement recordUnlinkedMovement(Client client, Double amount, String movementType) {
        ClientAccountMovement movement = new ClientAccountMovement();
        movement.setClient(client);
        movement.setAmount(amount);
        movement.setMovementType(movementType);
        movement.setCreationDate(LocalDate.now());
        movement.setTontineDelivery(null);
        return create(movement);
    }

    @Override
    public ClientAccountMovementRepository getRepository() {
        return (ClientAccountMovementRepository) repository;
    }
}
