package com.optimize.elykia.client.service;

import com.optimize.common.entities.enums.State;
import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.common.entities.exception.ResourceNotFoundException;
import com.optimize.common.entities.service.GenericService;
import com.optimize.elykia.client.dto.AccountDto;
import com.optimize.elykia.client.dto.AccountKpiDto;
import com.optimize.elykia.client.dto.AccountRespDto;
import com.optimize.elykia.client.entity.Account;
import com.optimize.elykia.client.entity.Client;
import com.optimize.elykia.client.enumeration.AccountStatus;
import com.optimize.elykia.client.enumeration.ClientType;
import com.optimize.elykia.client.mapper.AccountMapper;
import com.optimize.elykia.client.repository.AccountRepository;
import com.optimize.elykia.client.repository.ClientRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Objects;
import java.util.Optional;

@Service
@Transactional(readOnly = true)
@Slf4j
public class AccountService extends GenericService<Account, Long> {
    private final AccountMapper accountMapper;

    private final org.springframework.context.ApplicationEventPublisher eventPublisher;
    private final ClientRepository clientRepository;
    private final EntityManager entityManager;

    protected AccountService(AccountRepository repository, AccountMapper accountMapper,
            org.springframework.context.ApplicationEventPublisher eventPublisher, ClientRepository clientRepository,
            EntityManager entityManager) {
        super(repository);
        this.accountMapper = accountMapper;
        this.eventPublisher = eventPublisher;
        this.clientRepository = clientRepository;
        this.entityManager = entityManager;
    }

    @Transactional
    public AccountRespDto createAccount(AccountDto accountDto) {
        return createAccountResult(accountDto).account();
    }

    @Transactional
    public AccountCommandResult createAccountResult(AccountDto accountDto) {
        return openAccount(accountDto, AccountStatus.CREATED);
    }

    @Transactional
    public AccountRespDto syncAccount(AccountDto accountDto) {
        return syncAccountResult(accountDto).account();
    }

    /**
     * Synchronise un compte. Si le client en a déjà un, ce compte est renvoyé
     * (numéro et solde d'agence). Un compte seulement créé est activé avant l'envoi.
     */
    @Transactional
    public AccountCommandResult syncAccountResult(AccountDto accountDto) {
        return openAccount(accountDto, AccountStatus.ACTIF);
    }

    private AccountCommandResult openAccount(AccountDto accountDto, AccountStatus status) {
        Client client = requireActiveClient(accountDto.getClientId());
        lockClientAccount(client.getId());
        Account incoming = accountMapper.toEntity(accountDto);
        Optional<Account> existing = getRepository().findFirstByClient_Id(client.getId());
        if (existing.isPresent()) {
            Account found = existing.get();
            if (found.isDeleted()) {
                reactivate(found, incoming, status);
                Account saved = update(found);
                publishAccountCreationEvent(saved);
                return AccountCommandResult.created(saved);
            }
            if (!StringUtils.hasText(found.getAccountNumber())) {
                found.setAccountNumber(nextAccountNumber());
                found = update(found);
            }
            if (status == AccountStatus.ACTIF && found.getStatus() == AccountStatus.CREATED) {
                found.setStatus(AccountStatus.ACTIF);
                found = update(found);
                log.info("Compte {} du client {} activé lors de la synchronisation", found.getId(), client.getId());
            } else {
                log.info("Compte déjà existant pour le client {} : compte {}", client.getId(), found.getId());
            }
            return AccountCommandResult.alreadyExists(found, client);
        }
        if (!StringUtils.hasText(incoming.getAccountNumber())) {
            incoming.setAccountNumber(nextAccountNumber());
        }
        incoming.setStatus(status);
        Account saved = insertAccount(incoming, client);
        publishAccountCreationEvent(saved);
        return AccountCommandResult.created(saved);
    }

    /**
     * Sérialise les créations simultanées pour un même client afin que la seconde
     * requête voie le compte de la première au lieu de heurter la contrainte d'unicité.
     */
    private void lockClientAccount(Long clientId) {
        entityManager.createNativeQuery("SELECT pg_advisory_xact_lock(hashtext(?1))")
                .setParameter(1, "account:client:" + clientId)
                .getSingleResult();
    }

    private Account insertAccount(Account incoming, Client client) {
        try {
            return create(incoming);
        } catch (DataIntegrityViolationException ex) {
            log.warn("Création de compte refusée pour le client {} : contrainte d'unicité", client.getId());
            throw new CustomValidationException(AccountAlreadyExistsMessage.of(client, null));
        }
    }

    private void reactivate(Account existing, Account incoming, AccountStatus status) {
        existing.setState(State.ENABLED);
        existing.setAccountBalance(incoming.getAccountBalance());
        if (StringUtils.hasText(incoming.getAccountNumber())) {
            existing.setAccountNumber(incoming.getAccountNumber());
        } else if (!StringUtils.hasText(existing.getAccountNumber())) {
            existing.setAccountNumber(nextAccountNumber());
        }
        existing.setStatus(status);
    }

    /**
     * Même préfixe que le guichet ({@code 002102} + séquence). Le téléphone refuse
     * un compte sans numéro : une création API sans numéro doit en recevoir un.
     */
    private String nextAccountNumber() {
        long sequence = getRepository().count() + 1;
        for (int attempt = 0; attempt < 10_000; attempt++) {
            String candidate = "002102" + String.format("%04d", sequence + attempt);
            if (getRepository().findFirstByAccountNumber(candidate).isEmpty()) {
                return candidate;
            }
        }
        throw new CustomValidationException("Impossible d'attribuer un numéro de compte.");
    }

    private void publishAccountCreationEvent(Account account) {
        if (eventPublisher != null && account.getClient() != null) {
            Client client = clientRepository.findById(account.getClient().getId()).orElseThrow(
                    () -> new ResourceNotFoundException("Client non trouvé avec l'id: " + account.getClient().getId()));

            eventPublisher.publishEvent(new com.optimize.elykia.client.event.AccountCreatedEvent(
                    this,
                    account.getAccountBalance(),
                    client.getCollector(),
                    account.getAccountNumber()));
        }
    }

    /**
     * Refuse la création/modification de compte pour un client dont l'inscription
     * n'est pas encore validée (PENDING / REJECTED).
     */
    private Client requireActiveClient(Long clientId) {
        if (clientId == null) {
            throw new CustomValidationException("Le client est obligatoire pour créer un compte.");
        }
        Client client = clientRepository.findById(clientId)
                .orElseThrow(() -> new ResourceNotFoundException("Client non trouvé avec l'id: " + clientId));
        client.requireActiveForNewOperation();
        return client;
    }

    // MODIFIÉ : La méthode utilise maintenant le searchTerm pour filtrer les
    // résultats
    public Page<AccountRespDto> getAll(Pageable pageable, String searchTerm) {
        String effectiveSearchTerm = (searchTerm != null && !searchTerm.trim().isEmpty()) ? searchTerm : null;
        if (Objects.isNull(effectiveSearchTerm)) {
            return getRepository().findAccountsDto(State.DELETED, pageable);
        } else {
            return getRepository().findAccountsDtoWithSearch(effectiveSearchTerm, State.DELETED, pageable);
        }
    }

    public Page<AccountRespDto> getAllForCommercial(String commercial, Pageable pageable) {
        return getRepository().getAccountForCommercial(commercial, State.ENABLED, ClientType.CLIENT,
                AccountStatus.ACTIF, pageable);
    }

    public AccountKpiDto getAccountKpis() {
        return AccountKpiDto.builder()
                .activeCount(getRepository().countActiveAccounts(State.DELETED, AccountStatus.ACTIF))
                .inactiveCount(getRepository().countInactiveAccounts(State.DELETED, AccountStatus.ACTIF))
                .activeTotalBalance(getRepository().sumActiveAccountsBalance(State.DELETED, AccountStatus.ACTIF))
                .build();
    }

    // RESTAURÉ : Méthode privée pour construire la logique de recherche
    private Specification<Account> getSearchSpecification(String keyword) {
        final String searchKeyword = String.format("%%%s%%", keyword.toLowerCase());

        return (root, query, cb) -> {
            // Crée une jointure avec l'entité Client pour rechercher sur les noms
            jakarta.persistence.criteria.Join<Account, Client> clientJoin = root.join("client");
            jakarta.persistence.criteria.Predicate p = cb.or(
                    cb.like(cb.lower(root.get("accountNumber")), searchKeyword),
                    cb.like(cb.lower(clientJoin.get("firstname")), searchKeyword),
                    cb.like(cb.lower(clientJoin.get("lastname")), searchKeyword));

            // Crée les conditions de recherche (predicates)
            return cb.and(
                    p, cb.notEqual(root.get("state"), State.DELETED));
        };
    }

    @Transactional
    public AccountRespDto updateAccount(AccountDto accountDto, Long id) {
        requireActiveClient(accountDto.getClientId());
        accountDto.setId(id);
        Account existingOne = getById(id);
        Account account = accountMapper.toEntity(accountDto);
        account.setStatus(existingOne.getStatus()); // Preserve the status
        return AccountRespDto.fromAccount(update(account));
    }

    @Transactional
    public boolean changeStatus(Long id, AccountStatus status) {
        Account account = getById(id);
        if (AccountStatus.ACTIF.equals(status) && account.getClient() != null) {
            account.getClient().requireActiveForNewOperation();
        }
        account.setStatus(status);
        update(account);
        return Boolean.TRUE;
    }

    @Override
    public AccountRepository getRepository() {
        return (AccountRepository) super.getRepository();
    }

    /**
     * Crédite le solde d'un compte sous verrou (pas de mise à jour perdue entre deux crédits simultanés).
     * Seul point d'écriture d'un crédit venant d'un autre module : l'appelant enregistre la pièce
     * ({@code ClientAccountMovement}) dans la même transaction (plan tontine K19).
     *
     * @return le nouveau solde, arrondi au centime
     */
    @Transactional
    public BigDecimal creditBalance(Long accountId, BigDecimal amount) {
        if (amount == null || amount.signum() <= 0) {
            throw new CustomValidationException("Le montant à créditer doit être positif.");
        }
        Account account = getRepository().findById(accountId)
                .orElseThrow(() -> new ResourceNotFoundException("Compte non trouvé avec l'id: " + accountId));
        entityManager.refresh(account, LockModeType.PESSIMISTIC_WRITE);
        BigDecimal updated = BigDecimal.valueOf(account.getAccountBalance())
                .add(amount)
                .setScale(2, RoundingMode.HALF_UP);
        account.setAccountBalance(updated.doubleValue());
        return updated;
    }

    /** Débite le solde sous le même verrou que le crédit. Refuse un solde qui deviendrait négatif. */
    @Transactional
    public BigDecimal debitBalance(Long accountId, BigDecimal amount) {
        if (amount == null || amount.signum() <= 0) {
            throw new CustomValidationException("Le montant à débiter doit être positif.");
        }
        Account account = getRepository().findById(accountId)
                .orElseThrow(() -> new ResourceNotFoundException("Compte non trouvé avec l'id: " + accountId));
        entityManager.refresh(account, LockModeType.PESSIMISTIC_WRITE);
        BigDecimal current = BigDecimal.valueOf(account.getAccountBalance()).setScale(2, RoundingMode.HALF_UP);
        if (current.compareTo(amount) < 0) {
            throw new CustomValidationException("Le solde du compte client ne couvre pas le retrait demandé.");
        }
        BigDecimal updated = current.subtract(amount).setScale(2, RoundingMode.HALF_UP);
        account.setAccountBalance(updated.doubleValue());
        return updated;
    }
}
