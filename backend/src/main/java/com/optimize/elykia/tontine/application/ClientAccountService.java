package com.optimize.elykia.tontine.application;

import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.common.entities.service.GenericService;
import com.optimize.elykia.client.entity.Account;
import com.optimize.elykia.client.service.AccountService;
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
    private AccountService accountService;

    @Autowired
    public ClientAccountService(ClientAccountMovementRepository repository, Clock clock) {
        super(repository);
        this.clock = clock != null ? clock : Clock.systemDefaultZone();
    }

    /** Constructeur de commodité pour les tests unitaires sans contexte Spring. */
    public ClientAccountService(ClientAccountMovementRepository repository) {
        this(repository, Clock.systemDefaultZone());
    }

    @Autowired(required = false)
    public void setAccountService(AccountService accountService) {
        this.accountService = accountService;
    }

    /**
     * Verse un montant sur le compte du client (reliquat de remise, solde sans livraison) : la pièce
     * {@link ClientAccountMovement} et le crédit du solde sont écrits ensemble, jamais l'un sans l'autre (K19).
     */
    public ClientAccountMovement deposit(
            Client client,
            BigDecimal amount,
            String movementType,
            TontineDelivery tontineDelivery,
            String reference,
            String treasuryVoucherReference,
            Long settlementId) {
        if (!TontineMoney.isPositive(amount)) {
            throw new CustomValidationException("Le montant à verser au compte client doit être positif.");
        }
        Account account = client != null ? client.getAccount() : null;
        if (account == null || account.getId() == null) {
            throw new CustomValidationException("Le client n'a pas de compte pour y verser " + TontineMoney.formatFcfa(amount) + " FCFA.");
        }
        if (accountService == null) {
            throw new IllegalStateException("AccountService indisponible : crédit du compte client impossible.");
        }
        ClientAccountMovement movement = recordMovement(client, amount, movementType, tontineDelivery,
                reference, treasuryVoucherReference, settlementId);
        accountService.creditBalance(account.getId(), TontineMoney.of(amount));
        return movement;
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

    /**
     * Retrait du reliquat d'une remise annulée. Le versement d'origine reste lié à la livraison
     * ({@code UNIQUE (tontine_delivery_id)}). Le retrait est une ligne sans ce lien.
     */
    public ClientAccountMovement withdrawUnlinked(Client client, BigDecimal amount, String movementType, String reference) {
        if (!TontineMoney.isPositive(amount)) {
            throw new CustomValidationException("Le montant à retirer du compte client doit être positif.");
        }
        Account account = client != null ? client.getAccount() : null;
        if (account == null || account.getId() == null) {
            throw new CustomValidationException("Le client n'a pas de compte pour reprendre " + TontineMoney.formatFcfa(amount) + " FCFA.");
        }
        if (accountService == null) {
            throw new IllegalStateException("AccountService indisponible : débit du compte client impossible.");
        }
        accountService.debitBalance(account.getId(), TontineMoney.of(amount));
        return recordMovement(client, amount, movementType, null, reference, null, null);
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
