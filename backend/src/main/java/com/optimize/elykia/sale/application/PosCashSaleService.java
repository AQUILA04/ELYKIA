package com.optimize.elykia.sale.application;

import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.common.securities.models.User;
import com.optimize.common.securities.security.agency.AgencyContext;
import com.optimize.common.securities.security.services.UserService;
import com.optimize.elykia.client.entity.Client;
import com.optimize.elykia.client.enumeration.ClientType;
import com.optimize.elykia.client.service.ClientService;
import com.optimize.elykia.finance.api.CashSalesRegisterPort;
import com.optimize.elykia.finance.api.CashSalesRegisterPort.CashRegisterPaymentLine;
import com.optimize.elykia.inventory.application.ArticlesService;
import com.optimize.elykia.inventory.domain.Articles;
import com.optimize.elykia.inventory.domain.WarehouseReservationType;
import com.optimize.elykia.sale.domain.Credit;
import com.optimize.elykia.sale.domain.CreditArticles;
import com.optimize.elykia.sale.domain.SaleAuthenticityCodes;
import com.optimize.elykia.sale.domain.SaleChannel;
import com.optimize.elykia.sale.infrastructure.persistence.CreditRepository;
import com.optimize.elykia.sale.web.dto.PosArticleView;
import com.optimize.elykia.sale.web.dto.PosCashSaleRequest;
import com.optimize.elykia.sale.web.dto.PosCashSaleResponse;
import com.optimize.elykia.sale.web.dto.SaleReceiptView;
import com.optimize.elykia.shared.domain.OperationType;
import com.optimize.elykia.shared.security.UserPermissionConstant;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;

/**
 * Vente au comptoir : stock magasin de l'agence, client fiche ou comptoir, paiements multiples.
 * Aucune demande de sortie au nom d'un commercial.
 */
@Service
@Transactional
public class PosCashSaleService {

    private final CreditRepository creditRepository;
    private final ClientService clientService;
    private final ArticlesService articlesService;
    private final CreditArticlesService creditArticlesService;
    private final UserService userService;
    private final CashSalesRegisterPort cashSalesRegisterPort;
    private com.optimize.elykia.inventory.api.WarehouseStockPort warehouseStockPort;
    private SaleDayClosureService dayClosures;

    @Autowired(required = false)
    public void setDayClosures(SaleDayClosureService dayClosures) {
        this.dayClosures = dayClosures;
    }

    public PosCashSaleService(CreditRepository creditRepository,
                              ClientService clientService,
                              ArticlesService articlesService,
                              CreditArticlesService creditArticlesService,
                              UserService userService,
                              @Autowired(required = false) CashSalesRegisterPort cashSalesRegisterPort) {
        this.creditRepository = creditRepository;
        this.clientService = clientService;
        this.articlesService = articlesService;
        this.creditArticlesService = creditArticlesService;
        this.userService = userService;
        this.cashSalesRegisterPort = cashSalesRegisterPort;
    }

    @Autowired(required = false)
    public void setWarehouseStockPort(com.optimize.elykia.inventory.api.WarehouseStockPort warehouseStockPort) {
        this.warehouseStockPort = warehouseStockPort;
    }

    @Transactional(readOnly = true)
    public List<PosArticleView> searchArticles(String query) {
        Long agencyId = requireAgency();
        if (warehouseStockPort == null) {
            throw new IllegalStateException("Le moteur de stock magasin est indisponible.");
        }
        return articlesService.searchByLabel(query).stream()
                .map(article -> new PosArticleView(
                        article.getId(),
                        article.getCommercialName(),
                        article.getSellingPrice(),
                        safeAvailable(agencyId, article.getId())))
                .toList();
    }

    @PreAuthorize("hasAuthority('" + UserPermissionConstant.CASH_REGISTER_SALE + "')")
    public PosCashSaleResponse sell(PosCashSaleRequest request) {
        if (cashSalesRegisterPort == null || warehouseStockPort == null) {
            throw new IllegalStateException("La caisse ou le stock magasin est indisponible.");
        }
        if (request == null || request.lines() == null || request.lines().isEmpty()) {
            throw new CustomValidationException("Le panier est vide.");
        }
        Long agencyId = requireAgency();
        String actor = requireActor();
        if (dayClosures != null) {
            dayClosures.ensureWritable(agencyId, LocalDate.now());
        }
        Credit credit = new Credit();
        credit.setAgencyId(agencyId);
        credit.setType(OperationType.CASH);
        credit.setSaleChannel(SaleChannel.CASH_DESK);
        String clientName = attachBuyer(credit, request);
        credit.setArticles(new HashSet<>());
        for (PosCashSaleRequest.Line line : request.lines()) {
            if (line.articleId() == null || line.quantity() == null || line.quantity() <= 0) {
                throw new CustomValidationException("Chaque ligne doit avoir un article et une quantité.");
            }
            Articles article = articlesService.getById(line.articleId());
            CreditArticles row = new CreditArticles();
            row.setArticles(article);
            row.setQuantity(line.quantity());
            row.setUnitPrice(article.getSellingPrice());
            row.setUnitPurchaseCost(article.getPurchasePrice());
            credit.getArticles().add(row);
        }
        double gross = credit.getTotalAmountByCalcul();
        double discount = request.discountAmount() != null ? request.discountAmount() : 0.0;
        if (discount < 0 || discount >= gross) {
            throw new CustomValidationException("La remise doit être inférieure au total du panier.");
        }
        credit.setDiscountAmount(discount);
        credit.initializeAsPendingCashSale(LocalDate.now());
        double net = gross - discount;
        credit.setTotalAmount(net);
        credit.setTotalAmountPaid(net);
        credit.setDailyStake(net);
        List<CashRegisterPaymentLine> payments = toPayments(request, net);
        credit.setReference(SaleReferenceGenerator.generate(
                credit.getClientId() != null ? credit.getClientId().toString() : "COMPTOIR",
                ClientType.CLIENT));
        if (!credit.getReference().startsWith("CSH-")) {
            credit.setReference("CSH-" + credit.getReference());
        }
        credit.setAuthenticityCode(nextAuthenticityCode());
        credit = creditRepository.saveAndFlush(credit);
        credit.setCreditToCreditArticles();
        credit.getArticles().forEach(creditArticlesService::create);
        for (CreditArticles row : credit.getArticles()) {
            warehouseStockPort.reserveStock(
                    agencyId,
                    row.getArticlesId(),
                    WarehouseReservationType.CASH_SALE,
                    credit.getId(),
                    credit.getReference(),
                    clientName,
                    row.getQuantity(),
                    true,
                    actor);
        }
        cashSalesRegisterPort.recordPosPayments(
                credit.getId(),
                credit.getReference(),
                credit.getClientId(),
                clientName,
                null,
                LocalDate.now(),
                agencyId,
                payments);
        return new PosCashSaleResponse(
                credit.getId(),
                credit.getReference(),
                credit.getAuthenticityCode(),
                net,
                clientName,
                true);
    }

    @Transactional(readOnly = true)
    @PreAuthorize("hasAuthority('" + UserPermissionConstant.CASH_REGISTER_SALE + "')")
    public SaleReceiptView verify(String code) {
        String normalized = code == null ? "" : code.trim().toUpperCase();
        if (!SaleAuthenticityCodes.matches(normalized)) {
            return SaleReceiptView.unknown();
        }
        return creditRepository.findByAuthenticityCode(normalized)
                .filter(this::visibleHere)
                .map(this::toReceipt)
                .orElseGet(SaleReceiptView::unknown);
    }

    private SaleReceiptView toReceipt(Credit credit) {
        String name = StringUtils.hasText(credit.getCounterCustomerName())
                ? credit.getCounterCustomerName()
                : (credit.getClient() != null ? credit.getClient().getFullName() : "Client comptoir");
        List<String> lines = new ArrayList<>();
        if (credit.getArticles() != null) {
            for (CreditArticles row : credit.getArticles()) {
                String label = row.getArticles() != null ? row.getArticles().getCommercialName() : "Article";
                lines.add(row.getQuantity() + " × " + label);
            }
        }
        return new SaleReceiptView(
                true,
                null,
                credit.getReference(),
                name,
                credit.getBeginDate(),
                credit.getStatus() != null ? credit.getStatus().name() : null,
                credit.getTotalAmount() != null ? credit.getTotalAmount() : 0.0,
                lines,
                credit.getAuthenticityCode());
    }

    private boolean visibleHere(Credit credit) {
        Long agencyId = AgencyContext.getCurrentAgencyId();
        return agencyId == null || agencyId.equals(credit.getAgencyId());
    }

    private String attachBuyer(Credit credit, PosCashSaleRequest request) {
        if (request.clientId() != null) {
            Client client = clientService.getById(request.clientId());
            credit.setClient(client);
            credit.setClientType(ClientType.CLIENT);
            if (StringUtils.hasText(client.getAgencyCollector())) {
                credit.setCollector(client.getAgencyCollector());
            } else if (StringUtils.hasText(client.getCollector())) {
                credit.setCollector(client.getCollector());
            }
            return client.getFullName();
        }
        if (!StringUtils.hasText(request.counterCustomerName())) {
            throw new CustomValidationException("Indiquez un client ou le nom du client comptoir.");
        }
        credit.setCounterCustomerName(request.counterCustomerName().trim());
        credit.setCounterCustomerPhone(request.counterCustomerPhone());
        credit.setClientType(ClientType.CLIENT);
        return credit.getCounterCustomerName();
    }

    private List<CashRegisterPaymentLine> toPayments(PosCashSaleRequest request, double net) {
        if (request.payments() == null || request.payments().isEmpty()) {
            throw new CustomValidationException("Indiquez au moins un paiement.");
        }
        double paid = 0.0;
        List<CashRegisterPaymentLine> lines = new ArrayList<>();
        for (PosCashSaleRequest.Payment payment : request.payments()) {
            double amount = payment.amount() != null ? payment.amount() : 0.0;
            paid += amount;
            lines.add(new CashRegisterPaymentLine(payment.mode(), amount, payment.externalReference()));
        }
        if (Math.abs(paid - net) > 1.0) {
            throw new CustomValidationException("La somme des paiements doit couvrir le montant de la vente.");
        }
        return lines;
    }

    private String nextAuthenticityCode() {
        String code;
        do {
            code = SaleAuthenticityCodes.generate();
        } while (creditRepository.existsByAuthenticityCode(code));
        return code;
    }

    private int safeAvailable(Long agencyId, Long articleId) {
        try {
            return warehouseStockPort.getAvailableQuantity(agencyId, articleId);
        } catch (RuntimeException ex) {
            return 0;
        }
    }

    private Long requireAgency() {
        Long agencyId = AgencyContext.getCurrentAgencyId();
        if (agencyId == null) {
            throw new CustomValidationException("Aucune agence n'est sélectionnée pour cette caisse.");
        }
        return agencyId;
    }

    private String requireActor() {
        User user = userService.getCurrentUser();
        if (user == null || !StringUtils.hasText(user.getUsername())) {
            throw new CustomValidationException("Utilisateur de caisse introuvable.");
        }
        return user.getUsername();
    }
}
