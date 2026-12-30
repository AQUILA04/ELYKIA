package com.optimize.elykia.sale.application;

import com.optimize.common.entities.enums.State;
import com.optimize.common.entities.exception.ApplicationException;
import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.common.entities.exception.ResourceNotFoundException;
import com.optimize.common.securities.models.UserAccount;
import com.optimize.common.securities.repository.UserAccountRepository;
import com.optimize.common.securities.security.agency.AgencyContext;
import com.optimize.common.securities.security.services.UserDetailsImpl;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import com.optimize.elykia.client.entity.Client;
import com.optimize.elykia.client.enumeration.ClientType;
import com.optimize.elykia.client.service.ClientService;
import com.optimize.elykia.inventory.application.ArticlesService;
import com.optimize.elykia.inventory.domain.Articles;
import com.optimize.elykia.sale.api.AdhesionCreditPort;
import com.optimize.elykia.sale.domain.Credit;
import com.optimize.elykia.sale.domain.CreditArticleUnitPricePolicy;
import com.optimize.elykia.sale.domain.CreditArticles;
import com.optimize.elykia.sale.domain.CreditDailyStakeHistory;
import com.optimize.elykia.sale.domain.CreditPurpose;
import com.optimize.elykia.sale.domain.CreditStatus;
import com.optimize.elykia.sale.domain.Order;
import com.optimize.elykia.sale.infrastructure.persistence.CommercialMonthlyStockItemRepository;
import com.optimize.elykia.sale.infrastructure.persistence.CreditDailyStakeHistoryRepository;
import com.optimize.elykia.sale.infrastructure.persistence.CreditRepository;
import com.optimize.elykia.sale.web.dto.ChangeDailyStakeDto;
import com.optimize.elykia.sale.web.dto.CreditDailyStakeHistoryDto;
import com.optimize.elykia.sale.web.dto.CreditDto;
import com.optimize.elykia.sale.web.dto.CreditRespDto;
import com.optimize.elykia.sale.web.dto.DistributeArticleDto;
import com.optimize.elykia.sale.web.mapper.CreditMapper;
import com.optimize.elykia.shared.domain.OperationType;
import com.optimize.elykia.shared.monitoring.BusinessMetricsPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * Service applicatif dédié au cycle de vie des ventes à crédit ({@code CREDIT}) :
 * création, mise à jour, distribution mobile/terrain, validation, démarrage, modification de mise,
 * unicité par objet, synchronisation des indicateurs client et suppression douce.
 */
@Service
@Transactional
public class CreditSaleService {

    private final CreditRepository creditRepository;
    private final CreditMapper creditMapper;
    private final ClientService clientService;
    private final ArticlesService articlesService;
    private final CreditArticlesService creditArticlesService;
    private final CommercialMonthlyStockItemRepository commercialMonthlyStockItemRepository;
    private final CreditDailyStakeHistoryRepository creditDailyStakeHistoryRepository;
    private final CreditEnrichmentService creditEnrichmentService;
    private final CommercialStockSaleGateway commercialStockSaleGateway;
    private final SalePostStartPublisher postStartPublisher;
    private final Optional<AdhesionCreditPort> adhesionService;
    private final Optional<BusinessMetricsPublisher> metricsPublisher;
    private SaleDayClosureService dayClosures;
    private UserAccountRepository userAccounts;

    private SaleLimitsService saleLimits;
    private SaleSettings saleSettings;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    public void setSaleLimits(SaleLimitsService saleLimits) {
        this.saleLimits = saleLimits;
    }

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    public void setSaleSettings(SaleSettings saleSettings) {
        this.saleSettings = saleSettings;
    }

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    public void setDayClosures(SaleDayClosureService dayClosures) {
        this.dayClosures = dayClosures;
    }

    private com.optimize.elykia.client.service.ClientSecretaryVerificationGuard secretaryVerificationGuard;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    public void setSecretaryVerificationGuard(
            com.optimize.elykia.client.service.ClientSecretaryVerificationGuard secretaryVerificationGuard) {
        this.secretaryVerificationGuard = secretaryVerificationGuard;
    }

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    public void setUserAccounts(UserAccountRepository userAccounts) {
        this.userAccounts = userAccounts;
    }

    private com.optimize.common.securities.security.services.UserService userService;
    private com.optimize.elykia.client.api.CommercialPortfolioAccessPort portfolioAccessPort;
    private java.time.Clock clock;
    private org.springframework.context.ApplicationEventPublisher eventPublisher;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    public void setEventPublisher(org.springframework.context.ApplicationEventPublisher eventPublisher) {
        this.eventPublisher = eventPublisher;
    }

    @org.springframework.beans.factory.annotation.Autowired
    public void setUserService(com.optimize.common.securities.security.services.UserService userService) {
        this.userService = userService;
    }

    @org.springframework.beans.factory.annotation.Autowired
    public void setPortfolioAccessPort(com.optimize.elykia.client.api.CommercialPortfolioAccessPort portfolioAccessPort) {
        this.portfolioAccessPort = portfolioAccessPort;
    }

    @org.springframework.beans.factory.annotation.Autowired
    public void setClock(java.time.Clock clock) {
        this.clock = clock;
    }

    private java.time.LocalDate businessToday() {
        if (clock == null) {
            throw new CustomValidationException("Horloge applicative indisponible.");
        }
        return java.time.LocalDate.now(clock);
    }

    private void assertPromoterMaySell(Long clientId) {
        if (userService == null) {
            throw new CustomValidationException("Contrôle du commercial indisponible.");
        }
        com.optimize.elykia.client.api.CommercialWriteAccess.assertPromoterMayOperate(
                userService.getCurrentUser(),
                clientId,
                com.optimize.elykia.client.api.PortfolioActivityType.CREDIT,
                portfolioAccessPort);
    }

    public CreditSaleService(
            CreditRepository creditRepository,
            CreditMapper creditMapper,
            ClientService clientService,
            ArticlesService articlesService,
            CreditArticlesService creditArticlesService,
            CommercialMonthlyStockItemRepository commercialMonthlyStockItemRepository,
            CreditDailyStakeHistoryRepository creditDailyStakeHistoryRepository,
            CreditEnrichmentService creditEnrichmentService,
            CommercialStockSaleGateway commercialStockSaleGateway,
            SalePostStartPublisher postStartPublisher,
            Optional<AdhesionCreditPort> adhesionService,
            Optional<BusinessMetricsPublisher> metricsPublisher) {
        this.creditRepository = creditRepository;
        this.creditMapper = creditMapper;
        this.clientService = clientService;
        this.articlesService = articlesService;
        this.creditArticlesService = creditArticlesService;
        this.commercialMonthlyStockItemRepository = commercialMonthlyStockItemRepository;
        this.creditDailyStakeHistoryRepository = creditDailyStakeHistoryRepository;
        this.creditEnrichmentService = creditEnrichmentService;
        this.commercialStockSaleGateway = commercialStockSaleGateway;
        this.postStartPublisher = postStartPublisher;
        this.adhesionService = adhesionService;
        this.metricsPublisher = metricsPublisher;
    }

    public CreditRespDto createCredit(CreditDto creditDto) {
        CreditPurpose explicitPurpose = creditDto.getCreditPurpose() != null
                ? creditDto.getCreditPurpose() : CreditPurpose.PERSONAL;
        Credit credit = creditMapper.toEntity(creditDto);
        credit.setCreditPurpose(explicitPurpose);
        creditControlProcess(credit);
        creditUnicity(credit, dualCreditAuthorizationEnabled() ? explicitPurpose : null);

        CreditRespDto result = createAndProcessCredit(credit, creditDto.getClientId(),
                dualCreditAuthorizationEnabled() ? explicitPurpose : CreditPurpose.PERSONAL);
        metricsPublisher.ifPresent(m -> m.creditCreated(
                credit.getCollector(),
                credit.getType() != null ? credit.getType().name() : "CREDIT"));
        return result;
    }

    /** Livraison d'une commande : seul chemin de vente du commercial quand {@code SALE_DISTRIBUTION_ORDER_ONLY} est actif. */
    public Long transformOrderToCredit(Order order) {
        return transformOrderToCredit(order, null);
    }

    public Long transformOrderToCredit(Order order, OrderSaleTrace trace) {
        DistributeArticleDto distributeArticleDto = DistributeArticleDto.fromOrder(order);
        if (trace != null) {
            distributeArticleDto.setReference(trace.reference());
            distributeArticleDto.setConfirmedAmount(trace.confirmedAmount());
            distributeArticleDto.setOperationConsentCode(trace.operationConsentCode());
            distributeArticleDto.setSyncConsentCode(trace.syncConsentCode());
        }
        CreditRespDto credit = distribute(distributeArticleDto, true);
        return credit.id();
    }

    public void creditUnicity(Credit credit) {
        creditUnicity(credit, null);
    }

    public void creditUnicity(Credit credit, CreditPurpose explicitPurpose) {
        if (!ClientType.CLIENT.equals(credit.getClientType())) {
            return;
        }
        Long clientId = credit.getClientId();
        if (explicitPurpose == null) {
            if (creditRepository.hasCreditInProgress(clientId)) {
                metricsPublisher.ifPresent(m -> m.creditCreationFailed("DUPLICATE_IN_PROGRESS"));
                throw new CustomValidationException("Le client " + credit.getClient().getFullName()
                        + " possède déjà une vente en cours et ne peut donc pas bénéficier d'une autre vente !");
            }
            return;
        }
        if (creditRepository.hasCreditInProgressForPurpose(clientId, explicitPurpose)) {
            metricsPublisher.ifPresent(m -> m.creditCreationFailed("DUPLICATE_IN_PROGRESS"));
            throw new CustomValidationException("Le client " + credit.getClient().getFullName()
                    + " possède déjà une vente " + explicitPurpose + " en cours !");
        }
    }

    public void syncClientCreditFlagsAfterClose(Credit credit) {
        if (credit.getClientId() == null || !ClientType.CLIENT.equals(credit.getClientType())) {
            return;
        }
        Long clientId = credit.getClientId();
        CreditPurpose purpose = credit.getCreditPurpose() != null
                ? credit.getCreditPurpose() : CreditPurpose.PERSONAL;
        if (CreditPurpose.BUSINESS.equals(purpose)) {
            if (!creditRepository.hasCreditInProgressForPurpose(clientId, CreditPurpose.BUSINESS)) {
                clientService.updateBusinessCreditInProgress(clientId, Boolean.FALSE);
            }
        } else if (CreditPurpose.EVENT.equals(purpose)) {
            if (!creditRepository.hasCreditInProgressForPurpose(clientId, CreditPurpose.EVENT)) {
                clientService.updateEventCreditInProgress(clientId, Boolean.FALSE);
            }
        } else if (!creditRepository.hasCreditInProgressForPurpose(clientId, CreditPurpose.PERSONAL)) {
            clientService.updateCreditStatus(clientId, Boolean.FALSE);
        }
    }

    public Credit creditEnrichment(Credit credit) {
        if (creditEnrichmentService != null) {
            creditEnrichmentService.enrichCredit(credit);
            return creditRepository.saveAndFlush(credit);
        }
        return credit;
    }

    public CreditRespDto updateCredit(CreditDto creditDto, Long id) {
        creditDto.setId(id);
        Credit oldOne = getById(id);

        Credit credit = creditMapper.toEntity(creditDto);
        if (!List.of(CreditStatus.CREATED, CreditStatus.VALIDATED).contains(oldOne.getStatus())) {
            throw new CustomValidationException("Cette vente ne peut plus être modifier à ce stade !");
        }
        creditControlProcess(credit);
        oldOne.getArticles().forEach(creditArticlesService::delete);
        credit.setStatus(CreditStatus.CREATED);
        credit.setTotalAmountPaid(oldOne.getTotalAmountPaid());
        credit.setAdvance(oldOne.getAdvance());
        credit.setBeginDate(oldOne.getBeginDate());
        credit.checkAdvance();
        credit.setAccountingDate(oldOne.getAccountingDate());
        credit.setReleaseDate(oldOne.getReleaseDate());
        credit.setDailyPaid(oldOne.getDailyPaid());
        credit.setClientType(oldOne.getClientType());
        credit = creditRepository.saveAndFlush(credit);
        credit.setCreditToCreditArticles();
        credit.getArticles().forEach(creditArticlesService::create);
        return CreditRespDto.fromCredit(credit);
    }

    public void creditControlProcess(Credit credit) {
        Client client = clientService.getById(credit.getClientId());
        if (Objects.isNull(credit.getId())) {
            client.requireActiveForNewOperation();
            assertPromoterMaySell(client.getId());
        }
        credit.setCollector(client.getCollector());
        credit.setClient(client);
        if (credit.getType() == null) {
            credit.setType(OperationType.CREDIT);
        }
        credit.setClientType(Objects.nonNull(client.getClientType()) ? client.getClientType() : ClientType.CLIENT);
        assignAgency(credit);

        LocalDate now = businessToday();
        if (Objects.isNull(credit.getId())) {
            processNewCredit(credit, now);
        } else {
            processExistingCredit(credit, now);
        }

        setupCredit(credit, client);
    }

    public boolean changeDailyStake(ChangeDailyStakeDto dto) {
        Credit credit = getById(dto.creditId());
        credit.lifecyclePolicy().assertDailyStakeChangeAllowed(credit);

        CreditDailyStakeHistory history = new CreditDailyStakeHistory();
        history.setCredit(credit);
        history.setOldDailyStake(credit.getDailyStake());
        history.setNewDailyStake(dto.dailyStake());
        history.setChangeDate(LocalDateTime.now());
        history.setAmountRemaining(credit.getTotalAmountRemaining());
        creditDailyStakeHistoryRepository.save(history);

        credit.changeDailyStake(dto.dailyStake());
        creditRepository.saveAndFlush(credit);
        metricsPublisher.ifPresent(m -> m.creditDailyStakeChanged(credit.getId()));
        return Boolean.TRUE;
    }

    @Transactional(readOnly = true)
    public List<CreditDailyStakeHistoryDto> getDailyStakeHistory(Long creditId) {
        return creditDailyStakeHistoryRepository.findByCreditIdOrderByChangeDateDesc(creditId)
                .stream()
                .map(CreditDailyStakeHistoryDto::fromEntity)
                .toList();
    }

    public CreditRespDto distributeArticlesV2(DistributeArticleDto dto) {
        return distribute(dto, false);
    }

    private CreditRespDto distribute(DistributeArticleDto dto, boolean fromOrder) {
        if (!fromOrder && saleSettings != null && saleSettings.distributionOrderOnly()) {
            throw new CustomValidationException(
                    "La distribution directe est désactivée : créez une commande pour ce client puis livrez-la.");
        }
        dto.validateEntryArticles();
        if (dayClosures != null) {
            dayClosures.ensureWritable(com.optimize.common.securities.security.agency.AgencyContext.getCurrentAgencyId(), businessToday());
        }

        Client client = clientService.getById(dto.getClientId());
        client.validateClientOperation();
        client.requireActiveForNewOperation();
        assertPromoterMaySell(client.getId());
        if (secretaryVerificationGuard != null) {
            secretaryVerificationGuard.assertCanValidateOrSell(client);
        }

        Credit clientCredit = Credit.buildDistribution(client, dto);
        prepareDistributionCredit(clientCredit, client);
        CreditPurpose requested = dto.getCreditPurpose() != null
                ? dto.getCreditPurpose() : CreditPurpose.PERSONAL;
        boolean dualCredit = dualCreditAuthorizationEnabled();
        CreditPurpose explicitPurpose = dualCredit ? requested : CreditPurpose.PERSONAL;
        clientCredit.setCreditPurpose(explicitPurpose);
        creditUnicity(clientCredit, dualCredit ? explicitPurpose : null);

        if (StringUtils.hasText(dto.getReference())) {
            if (creditRepository.existsByReference(dto.getReference())) {
                return CreditRespDto.fromCredit(creditRepository.findByReference(dto.getReference()).orElseThrow());
            }
            clientCredit.setReference(dto.getReference());
        }

        creditRepository.saveAndFlush(clientCredit);
        consumeDistributionStock(clientCredit);
        clientCredit.setUp();
        clientCredit.checkAdvance();
        DistributionTerms.assertConsistent(clientCredit);
        if (saleLimits != null) {
            saleLimits.assertWithinCommercialLimit(clientCredit.getCollector(),
                    clientCredit.getTotalAmountRemaining() != null ? clientCredit.getTotalAmountRemaining() : 0.0);
        }
        if (clientCredit.getTotalAmount() != null && clientCredit.getTotalAmount() > 0) {
            adhesionService.ifPresent(port -> port.assertCreditAllowed(client, explicitPurpose, clientCredit.getTotalAmount()));
        }
        clientCredit.validate();
        clientCredit.start();
        creditRepository.saveAndFlush(clientCredit);
        postStartPublisher.publishAfterStart(clientCredit);

        markPurposeInProgress(client.getId(), explicitPurpose);
        return CreditRespDto.fromCredit(clientCredit);
    }

    public Boolean validateCredit(Long creditId) {
        Credit credit = getById(creditId);
        credit.validate();
        creditRepository.saveAndFlush(credit);
        if (eventPublisher != null) {
            java.time.LocalDate day = credit.getAccountingDate() != null
                    ? credit.getAccountingDate()
                    : credit.getBeginDate();
            if (day == null && clock != null) {
                day = businessToday();
            }
            eventPublisher.publishEvent(new com.optimize.elykia.sale.event.SalePayrollTouchEvent(
                    this, credit.getCommercialUsername(), day, credit.getReference()));
        }
        return Boolean.TRUE;
    }

    public Boolean startCredit(Long creditId, Boolean distribution) {
        Credit credit = getById(creditId);
        credit.lifecyclePolicy().validateBeforeStart(credit);
        assignAgency(credit);
        if (Boolean.FALSE.equals(distribution) && !credit.isTontine()) {
            releaseWarehouseStockForCreditStart(credit);
        }

        credit.start();
        creditRepository.saveAndFlush(credit);

        postStartPublisher.publishAfterStart(credit);
        return Boolean.TRUE;
    }

    public boolean deleteSoft(Long id) throws ApplicationException {
        Credit credit = getById(id);
        credit.lifecyclePolicy().assertSoftDeleteAllowed(credit);
        credit.setState(State.DELETED);
        creditRepository.saveAndFlush(credit);
        syncClientCreditFlagsAfterClose(credit);
        return true;
    }

    public void updateReleasePrinted(LocalDate releaseDate) {
        creditRepository.updateReleasePrinted(releaseDate);
    }

    private Credit getById(Long id) {
        return creditRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("resource.not.found"));
    }

    private CreditRespDto createAndProcessCredit(Credit credit, Long clientId, CreditPurpose explicitPurpose) {
        credit = creditRepository.save(credit);
        credit.setCreditToCreditArticles();
        credit.getArticles().forEach(creditArticlesService::create);
        markPurposeInProgress(clientId, explicitPurpose);

        if (creditEnrichmentService != null) {
            creditEnrichmentService.enrichCredit(credit);
            credit = creditRepository.saveAndFlush(credit);
        }

        return CreditRespDto.fromCredit(creditEnrichment(credit));
    }

    private void processNewCredit(Credit credit, LocalDate now) {
        credit.getArticles().forEach(article -> {
            Articles oneArticle = articlesService.getById(article.getArticlesId());
            article.setArticles(oneArticle);

            setStorePricing(article, oneArticle);
        });
    }

    private void processExistingCredit(Credit credit, LocalDate now) {
        Credit oldOne = getById(credit.getId());
        Set<CreditArticles> creditArticles = new HashSet<>();

        for (CreditArticles newOne : credit.getArticles()) {
            matchWithExistingArticle(newOne, oldOne);

            if (Objects.isNull(newOne.getId())) {
                setNewArticleDefaults(newOne, now, credit.getCollector());
            }
            creditArticles.add(newOne);
        }

        credit.setArticles(creditArticles);
    }

    private void matchWithExistingArticle(CreditArticles newOne, Credit oldOne) {
        for (CreditArticles existingOne : oldOne.getArticles()) {
            if (newOne.getArticlesId().equals(existingOne.getArticlesId())) {
                newOne.setUnitPrice(existingOne.getUnitPrice());
                newOne.setId(existingOne.getId());
                newOne.setArticles(existingOne.getArticles());
                newOne.setStockItemId(existingOne.getStockItemId());
                break;
            }
        }
    }

    /**
     * Crédit magasin : prix catalogue à crédit de l'article. La marchandise sort du magasin de l'agence au démarrage
     * (coût FIFO du magasin) ; le stock d'un commercial n'intervient jamais.
     */
    private void setStorePricing(CreditArticles article, Articles oneArticle) {
        if (!CreditArticleUnitPricePolicy.isUnitPriceMutable(article)) {
            return;
        }
        Double unitPrice = oneArticle.getCreditSalePrice();
        if (unitPrice == null || unitPrice <= 0) {
            throw new CustomValidationException(
                    "Prix de vente à crédit indisponible au catalogue pour l'article : " + oneArticle.getCommercialName());
        }
        article.setUnitPrice(unitPrice);
        article.setStockItemId(null);
    }

    private void setNewArticleDefaults(CreditArticles article, LocalDate now, String collector) {
        Articles oneArticle = articlesService.getById(article.getArticlesId());
        article.setArticles(oneArticle);
        setStorePricing(article, oneArticle);
    }

    private void prepareDistributionCredit(Credit credit, Client client) {
        credit.setCollector(client.getCollector());
        credit.setClient(client);
        credit.getArticles().forEach(article -> {
            Articles oneArticle = articlesService.getById(article.getArticlesId());
            article.setArticles(oneArticle);
        });
        if (credit.getCreditPurpose() == null) {
            credit.setCreditPurpose(CreditPurpose.PERSONAL);
        }
        credit.setType(OperationType.CREDIT);
        credit.setClientType(Objects.nonNull(client.getClientType()) ? client.getClientType() : ClientType.CLIENT);
        assignAgency(credit);
        if (!StringUtils.hasText(credit.getReference())) {
            credit.setReference(SaleReferenceGenerator.generate(client.getId().toString(), credit.getClientType()));
        }
        credit.setCreditToCreditArticles();
    }

    private void consumeDistributionStock(Credit credit) {
        String collector = credit.getCollector();
        credit.getArticles().forEach(line -> {
            Articles article = line.getArticles();
            String articleName = article != null ? article.getCommercialName() : "article";
            int quantity = line.getQuantity() != null ? line.getQuantity() : 0;
            try {
                var result = commercialStockSaleGateway.sell(
                        collector,
                        line.getArticlesId(),
                        articleName,
                        quantity,
                        article != null ? article.getCreditSalePrice() : null,
                        credit.getId(),
                        credit.getReference(),
                        businessToday(),
                        null,
                        collector);
                if (CreditArticleUnitPricePolicy.isUnitPriceMutable(line)) {
                    line.setUnitPrice(result.averageSalePrice());
                }
                line.setUnitPurchaseCost(result.averagePurchaseCost());
            } catch (CustomValidationException ex) {
                if (ex.getMessage() != null && ex.getMessage().startsWith("Stock manquant")) {
                    metricsPublisher.ifPresent(m -> m.creditDistributionStockOut(collector));
                }
                throw ex;
            }
        });
    }

    /**
     * Une vente créée par un profil global n'a pas d'agence de requête. On reprend celle du
     * commercial du client, sinon celle du compte connecté, pour que le démarrage puisse
     * sortir le stock magasin quand plusieurs agences existent.
     */
    private void assignAgency(Credit credit) {
        if (credit.getAgencyId() != null) {
            return;
        }
        Long agencyId = AgencyContext.getCurrentAgencyId();
        if (agencyId == null && userAccounts != null && StringUtils.hasText(credit.getCollector())) {
            agencyId = userAccounts.findByUsername(credit.getCollector().trim())
                    .map(UserAccount::getCurrentAgencyId)
                    .orElse(null);
        }
        if (agencyId == null) {
            Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
            if (authentication != null && authentication.getPrincipal() instanceof UserDetailsImpl details) {
                agencyId = details.getAgencyId();
            }
        }
        if (agencyId == null && credit.getClient() != null) {
            agencyId = credit.getClient().getAgencyId();
        }
        credit.setAgencyId(com.optimize.common.securities.security.agency.AgencyWriteAccess.requireAgency(agencyId));
    }

    private void markPurposeInProgress(Long clientId, CreditPurpose purpose) {
        if (CreditPurpose.BUSINESS.equals(purpose)) {
            clientService.updateBusinessCreditInProgress(clientId, Boolean.TRUE);
        } else if (CreditPurpose.EVENT.equals(purpose)) {
            clientService.updateEventCreditInProgress(clientId, Boolean.TRUE);
        } else {
            clientService.updateCreditStatus(clientId, Boolean.TRUE);
        }
    }

    private void setupCredit(Credit credit, Client client) {
        credit.setUp();
        if (credit.getCreditPurpose() == null) {
            credit.setCreditPurpose(CreditPurpose.PERSONAL);
        }
        if (credit.getTotalAmount() != null && credit.getTotalAmount() > 0) {
            adhesionService.ifPresent(port -> port.assertCreditAllowed(
                    client, credit.getCreditPurpose(), credit.getTotalAmount()));
        }

        credit.setClient(client);
        credit.setType(OperationType.CREDIT);
        credit.checkAdvance();
        credit.setClientType(Objects.nonNull(client.getClientType()) ? client.getClientType() : ClientType.CLIENT);

        if (!StringUtils.hasText(credit.getReference())) {
            credit.setReference(SaleReferenceGenerator.generate(client.getId().toString(), credit.getClientType()));
        }
    }

    private com.optimize.elykia.inventory.api.WarehouseStockPort warehouseStockPort;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    public void setWarehouseStockPort(com.optimize.elykia.inventory.api.WarehouseStockPort warehouseStockPort) {
        this.warehouseStockPort = warehouseStockPort;
    }

    private void releaseWarehouseStockForCreditStart(Credit credit) {
        List<String> articleOutOfStock = new ArrayList<>();
        credit.getArticles().forEach(article -> {
            int requested = article.getQuantity() != null ? article.getQuantity() : 0;
            if (warehouseStockPort == null) {
                throw new IllegalStateException("Le moteur de stock magasin est indisponible.");
            }
            boolean available = warehouseStockPort.getAvailableQuantity(credit.getAgencyId(), article.getArticlesId()) >= requested;
            if (!available) {
                articleOutOfStock.add(article.getArticles().getCommercialName());
            }
        });

        if (!articleOutOfStock.isEmpty()) {
            metricsPublisher.ifPresent(m -> m.creditStartStockOut(credit.getCollector()));
            throw new CustomValidationException("Stock manquant pour démarrer le crédit: Articles Manquants: "
                    + String.join("; \n", articleOutOfStock));
        }

        if (credit.getArticles() != null) {
            String actor = credit.getCollector() != null ? credit.getCollector() : "SYSTEM";
            credit.getArticles().forEach(line -> {
                if (warehouseStockPort == null) {
                    throw new IllegalStateException("Le moteur de stock magasin est indisponible.");
                }
                warehouseStockPort.releaseStockWithFifo(
                            credit.getAgencyId(),
                            line.getArticlesId(),
                            line.getQuantity() != null ? line.getQuantity() : 0,
                            0,
                            "CREDIT_WAREHOUSE_RELEASE",
                            "CREDIT",
                            credit.getId(),
                            credit.getReference(),
                            credit.getCollector(),
                            "Démarrage crédit depuis le magasin " + credit.getReference(),
                            actor);
            });
        }
    }

    private boolean dualCreditAuthorizationEnabled() {
        return adhesionService.map(AdhesionCreditPort::isDualCreditAuthorizationEnabled).orElse(false);
    }
}
