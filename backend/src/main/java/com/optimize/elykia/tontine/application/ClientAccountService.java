package com.optimize.elykia.tontine.application;

import com.optimize.common.entities.service.GenericService;
import com.optimize.elykia.client.entity.Client;
import com.optimize.elykia.tontine.domain.ClientAccountMovement;
import com.optimize.elykia.tontine.domain.TontineDelivery;
import com.optimize.elykia.tontine.domain.TontineMoney;
import com.optimize.elykia.tontine.infrastructure.persistence.ClientAccountMovementRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;

@Service
@Transactional
public class ClientAccountService extends GenericService<ClientAccountMovement, Long> {

    private final Clock clock;

    @Autowired
    public ClientAccountService(ClientAccountMovementRepository repository, Clock clock) {
        super(repository);
        this.clock = clock != null ? clock : Clock.systemDefaultZone();
    }

    /** Constructeur de commodité pour les tests unitaires sans contexte Spring. */
    public ClientAccountService(ClientAccountMovementRepository repository) {
        this(repository, Clock.systemDefaultZone());
    }

    public ClientAccountMovement recordMovement(
            Client client,
            BigDecimal amount,
            String movementType,
            TontineDelivery tontineDelivery,
            String reference,
            String treasuryVoucherReference,
            Long settlementId) {
        ClientAccountMovement movement = new ClientAccountMovement();
        movement.setClient(client);
        movement.setAmount(TontineMoney.of(amount));
        movement.setMovementType(movementType);
        movement.setCreationDate(LocalDate.now(clock));
        movement.setTontineDelivery(tontineDelivery);
        movement.setReference(reference);
        movement.setTreasuryVoucherReference(treasuryVoucherReference);
        movement.setSettlementId(settlementId);
        return create(movement);
    }

    /** Surcharge historique conservée pour les appelants existants (reliquat de remise). */
    public ClientAccountMovement recordMovement(Client client, Double amount, String movementType, TontineDelivery tontineDelivery) {
        String ref = tontineDelivery != null && tontineDelivery.getId() != null
                ? "REL-DEL-" + tontineDelivery.getId()
                : null;
        return recordMovement(client, TontineMoney.of(amount), movementType, tontineDelivery, ref, null, null);
    }

    @Override
    public ClientAccountMovementRepository getRepository() {
        return (ClientAccountMovementRepository) repository;
    }
}
