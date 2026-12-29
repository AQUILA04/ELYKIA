package com.optimize.elykia.sale.application;

import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.common.entities.exception.ResourceNotFoundException;
import com.optimize.elykia.client.entity.Client;
import com.optimize.elykia.client.enumeration.ClientType;
import com.optimize.elykia.client.service.ClientService;
import com.optimize.elykia.inventory.application.ArticlesService;
import com.optimize.elykia.inventory.domain.Articles;
import com.optimize.elykia.finance.api.CashSalesRegisterPort;
import com.optimize.elykia.sale.api.CreditRecoveryUseCase;
import com.optimize.elykia.sale.api.RecordRecoveryCommand;
import com.optimize.elykia.sale.api.WarehouseCashSalePricingPort;
import com.optimize.elykia.sale.domain.CommercialMonthlyStockCashSalePricing;
import com.optimize.elykia.sale.domain.Credit;
import com.optimize.elykia.sale.domain.CreditStatus;
import com.optimize.elykia.sale.domain.RecoverySource;
import com.optimize.elykia.sale.infrastructure.persistence.CreditRepository;
import com.optimize.elykia.sale.web.dto.CreditDto;
import com.optimize.elykia.sale.web.dto.CreditRespDto;
import com.optimize.elykia.sale.web.mapper.CreditMapper;
import com.optimize.elykia.shared.domain.OperationType;
import com.optimize.elykia.shared.monitoring.BusinessMetricsPublisher;
import com.optimize.elykia.shared.security.UserPermissionConstant;
import org.springframework.context.annotation.Lazy;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDate;
import java.util.Objects;
import java.util.Optional;

/**
 * Service applicatif dédié au cycle de vie des ventes au comptant ({@code CASH}) :
 * création avec réservation magasin, clôture à la livraison, annulation avant livraison et rejet de modification.
 *
 * @deprecated vente comptant de la première génération, passée par le stock et le « à verser » du commercial d'agence.
 * Remplacée par {@link PosCashSaleService} (caisse indépendante des commerciaux). La création est refusée ;
 * l'annulation et la remise restent pour les ventes déjà saisies, jusqu'au nettoyage après la mise en production.
 */
@Deprecated(since = "2.26.0", forRemoval = true)
@Service
@Transactional
public class CashSaleService {

    private final CreditRepository creditRepository;
    private final CreditMapper creditMapper;
    private final ClientService clientService;
    private final ArticlesService articlesService;
    private final CreditArticlesService creditArticlesService;
    private final Optional<WarehouseCashSalePricingPort> cashSalePricingService;
    private final Optional<BusinessMetricsPublisher> metricsPublisher;
    private final StockRequestService stockRequestService;
    private final CreditRecoveryUseCase creditRecoveryUseCase;
    private CashSalesRegisterPort cashSalesRegisterPort;
    private org.springframework.context.ApplicationEventPublisher eventPublisher;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    public void setEventPublisher(org.springframework.context.ApplicationEventPublisher eventPublisher) {
        this.eventPublisher = eventPublisher;
    }

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    public void setCashSalesRegisterPort(CashSalesRegisterPort cashSalesRegisterPort) {
        this.cashSalesRegisterPort = cashSalesRegisterPort;
    }

    public CashSaleService(
            CreditRepository creditRepository,
            CreditMapper creditMapper,
            ClientService clientService,
            ArticlesService articlesService,
            CreditArticlesService creditArticlesService,
            Optional<WarehouseCashSalePricingPort> cashSalePricingService,
            Optional<BusinessMetricsPublisher> metricsPublisher,
            @Lazy StockRequestService stockRequestService,
            @Lazy CreditRecoveryUseCase creditRecoveryUseCase) {
        this.creditRepository = creditRepository;
        this.creditMapper = creditMapper;
        this.clientService = clientService;
        this.articlesService = articlesService;
        this.creditArticlesService = creditArticlesService;
        this.cashSalePricingService = cashSalePricingService;
        this.metricsPublisher = metricsPublisher;
        this.stockRequestService = stockRequestService;
        this.creditRecoveryUseCase = creditRecoveryUseCase;
    }

    /**
     * @deprecated passait par le commercial d'agence et comptait l'encaissement deux fois (caisse et « à verser »).
     * Utiliser {@code POST /api/v2/cash-sales} ({@link PosCashSaleService#sell}).
     */
    @Deprecated(since = "2.26.0", forRemoval = true)
    @PreAuthorize("hasAuthority('" + UserPermissionConstant.CASH_REGISTER_SALE + "')")
    public CreditRespDto createCashSale(CreditDto creditDto) {
        throw new CustomValidationException(
                "La vente comptant se fait désormais au point de vente (Ventes > Caisse > Point de vente).");
    }

    /** Ancienne implémentation, gardée pour lecture jusqu'au nettoyage ; plus jamais appelée. */
    @SuppressWarnings("unused")
    private CreditRespDto legacyCreateCashSale(CreditDto creditDto) {
        Credit credit = creditMapper.toEntity(creditDto);
        Client client = clientService.getById(credit.getClientId());

        attachClient(credit, client);

        if (!StringUtils.hasText(credit.getReference())) {
            String ref = SaleReferenceGenerator.generate(client.getId().toString(), credit.getClientType());
            credit.setReference("CSH-" + ref);
        }

        if (Objects.isNull(credit.getId())) {
            credit.getArticles().forEach(article -> {
                Articles loaded = articlesService.getById(article.getArticlesId());
                article.setArticles(loaded);
                if (cashSalePricingService.isPresent()) {
                    cashSalePricingService.get().quoteWarehouse(
                            loaded,
                            article.getRequestedSalePackMode(),
                            article.getRequestedPackCount(),
                            article.getRequestedUnitsPerPack(),
                            article.getQuantity()).apply(article);
                } else {
                    article.setUnitPrice(CommercialMonthlyStockCashSalePricing.resolveSaleUnitPrice(article));
                }
            });
        }

        credit.initializeAsPendingCashSale(LocalDate.now());

        if (!StringUtils.hasText(credit.getCollector())) {
            throw new CustomValidationException(
                    "Cette vente comptant exige un commercial rattaché au client.");
        }

        credit = creditRepository.save(credit);
        creditRepository.saveAndFlush(credit);

        credit.setCreditToCreditArticles();
        credit.getArticles().forEach(creditArticlesService::create);
        reserveWarehouseForCashSale(credit);
        recordInitialRecovery(credit);
        recordCashRegisterReceipt(credit, client);
        return CreditRespDto.fromCredit(credit);
    }

    public CreditRespDto updateCashSale(CreditDto creditDto, Long id) {
        throw new CustomValidationException(
                "Une vente comptant ne peut plus être modifiée. Annulez-la et enregistrez-la de nouveau.");
    }

    public void settleCashSaleOnDelivery(Long creditId) {
        Credit credit = creditRepository.findById(creditId)
                .orElseThrow(() -> new ResourceNotFoundException("resource.not.found"));
        if (!credit.awaitingWarehouseDelivery()) {
            throw new CustomValidationException("Cette vente comptant n'est pas en attente de livraison.");
        }
        credit.settleAfterWarehouseDelivery();
        creditRepository.saveAndFlush(credit);
        metricsPublisher.ifPresent(m -> m.creditSettled(credit.getCollector()));
        publishPayrollTouch(credit);
    }

    @PreAuthorize("hasAuthority('" + UserPermissionConstant.CASH_REGISTER_SALE + "')")
    public void cancelPendingCashSale(Long creditId) {
        Credit credit = creditRepository.findById(creditId)
                .orElseThrow(() -> new ResourceNotFoundException("resource.not.found"));
        if (!credit.isCash() || !credit.awaitingWarehouseDelivery()
                || !CreditStatus.VALIDATED.equals(credit.getStatus())) {
            throw new CustomValidationException("Cette vente comptant ne peut plus être annulée.");
        }
        releaseWarehouseReservation(credit);
        stockRequestService.cancelLinkedCashSaleRequest(credit.getId());
        creditRecoveryUseCase.reverseCollectionsForCancelledCashSale(credit);
        if (cashSalesRegisterPort != null && cashSalesRegisterPort.hasPosPayments(credit.getId())) {
            String clientName = credit.getCounterCustomerName() != null
                    ? credit.getCounterCustomerName()
                    : (credit.getClient() != null ? credit.getClient().getFullName() : null);
            cashSalesRegisterPort.reversePosPayments(credit.getId(), credit.getReference(), credit.getClientId(),
                    clientName, credit.getCollector(), LocalDate.now(), credit.getAgencyId(),
                    credit.getDiscountAmount() != null ? credit.getDiscountAmount() : 0.0);
            credit.setStatus(CreditStatus.CANCELLED);
            credit.setPendingWarehouseDelivery(false);
            credit.setTotalAmountRemaining(0.0);
            credit.setRemainingDaysCount(0);
            credit.setEffectiveEndDate(null);
            creditRepository.saveAndFlush(credit);
            publishPayrollTouch(credit);
            return;
        }
        credit.setStatus(CreditStatus.CANCELLED);
        credit.setPendingWarehouseDelivery(false);
        credit.setTotalAmountRemaining(0.0);
        credit.setRemainingDaysCount(0);
        credit.setEffectiveEndDate(null);
        creditRepository.saveAndFlush(credit);
        recordCashRegisterReversal(credit);
        publishPayrollTouch(credit);
    }

    private void publishPayrollTouch(Credit credit) {
        if (eventPublisher == null || credit == null) {
            return;
        }
        java.time.LocalDate day = credit.getAccountingDate() != null
                ? credit.getAccountingDate()
                : credit.getBeginDate();
        eventPublisher.publishEvent(new com.optimize.elykia.sale.event.SalePayrollTouchEvent(
                this, credit.getCommercialUsername(), day, credit.getReference()));
    }

    private void recordCashRegisterReceipt(Credit credit, Client client) {
        if (credit.getTotalAmount() == null) {
            return;
        }
        if (cashSalesRegisterPort == null) {
            throw new IllegalStateException("La caisse ventes comptant est indisponible.");
        }
        String clientName = client != null ? client.getFullName() : null;
        cashSalesRegisterPort.recordCashSaleReceipt(credit.getId(), credit.getReference(), credit.getTotalAmount(),
                credit.getClientId(), clientName, credit.getCollector(), null, LocalDate.now(), credit.getAgencyId());
    }

    private void recordCashRegisterReversal(Credit credit) {
        if (credit.getTotalAmount() == null) {
            return;
        }
        if (cashSalesRegisterPort == null) {
            throw new IllegalStateException("La caisse ventes comptant est indisponible.");
        }
        String clientName = credit.getClient() != null ? credit.getClient().getFullName() : null;
        cashSalesRegisterPort.recordCashSaleReversal(credit.getId(), credit.getReference(), credit.getTotalAmount(),
                credit.getClientId(), clientName, credit.getCollector(), null, LocalDate.now(), credit.getAgencyId());
    }

    private void attachClient(Credit credit, Client client) {
        credit.setClient(client);
        if (StringUtils.hasText(client.getAgencyCollector())) {
            credit.setAgencyCommercial(client.getAgencyCollector());
            credit.setCollector(client.getAgencyCollector());
        } else {
            credit.setCollector(client.getCollector());
        }
        credit.setClientType(ClientType.CLIENT);
        credit.setType(OperationType.CASH);
    }

    private com.optimize.elykia.inventory.api.WarehouseStockPort warehouseStockPort;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    public void setWarehouseStockPort(com.optimize.elykia.inventory.api.WarehouseStockPort warehouseStockPort) {
        this.warehouseStockPort = warehouseStockPort;
    }

    private void reserveWarehouseForCashSale(Credit credit) {
        if (credit.getArticles() == null) {
            return;
        }
        String clientName = credit.getClient() != null ? credit.getClient().getFullName() : credit.getCollector();
        String actor = credit.getCollector() != null ? credit.getCollector() : "SYSTEM";
        credit.getArticles().forEach(line -> {
            int quantity = line.getQuantity() == null ? 0 : line.getQuantity();
            if (quantity <= 0) {
                return;
            }
            requireWarehouseStockPort().reserveStock(
                        credit.getAgencyId(),
                        line.getArticlesId(),
                        com.optimize.elykia.inventory.domain.WarehouseReservationType.CASH_SALE,
                        credit.getId(),
                        credit.getReference(),
                        clientName,
                        quantity,
                        true,
                        actor);
        });
    }

    private void releaseWarehouseReservation(Credit credit) {
        if (credit.getArticles() == null) {
            return;
        }
        String actor = credit.getCollector() != null ? credit.getCollector() : "SYSTEM";
        requireWarehouseStockPort().releaseReservationsForReference(
                com.optimize.elykia.inventory.domain.WarehouseReservationType.CASH_SALE,
                credit.getId(),
                actor);
    }

    private com.optimize.elykia.inventory.api.WarehouseStockPort requireWarehouseStockPort() {
        if (warehouseStockPort == null) {
            throw new IllegalStateException("Le moteur de stock magasin est indisponible.");
        }
        return warehouseStockPort;
    }

    private void recordInitialRecovery(Credit credit) {
        RecordRecoveryCommand command = new RecordRecoveryCommand(
                credit.getId(),
                credit.getTotalAmount(),
                null,
                credit.getCommercialUsername(),
                0.0,
                0.0,
                null,
                null,
                null,
                RecoverySource.INITIAL_SALE
        );
        creditRecoveryUseCase.recordInitialSaleRecovery(credit, command);
    }

}
