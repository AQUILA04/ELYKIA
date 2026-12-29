package com.optimize.elykia.sale.application;

import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.common.securities.models.User;
import com.optimize.common.securities.security.agency.AgencyContext;
import com.optimize.common.securities.security.services.UserDetailsImpl;
import com.optimize.common.securities.security.services.UserService;
import com.optimize.elykia.client.entity.Client;
import com.optimize.elykia.client.enumeration.ClientType;
import com.optimize.elykia.client.service.ClientService;
import com.optimize.elykia.finance.api.CashSalesRegisterPort;
import com.optimize.elykia.finance.api.CashSalesRegisterPort.CashRegisterPaymentLine;
import com.optimize.elykia.inventory.api.WarehouseStockPort;
import com.optimize.elykia.inventory.application.ArticlesService;
import com.optimize.elykia.inventory.domain.Articles;
import com.optimize.elykia.inventory.domain.SalePackMode;
import com.optimize.elykia.inventory.domain.WarehouseReservationType;
import com.optimize.elykia.inventory.web.dto.FifoConsumptionResult;
import com.optimize.elykia.sale.api.WarehouseCashSalePricingPort;
import com.optimize.elykia.sale.domain.Credit;
import com.optimize.elykia.sale.domain.CreditArticles;
import com.optimize.elykia.sale.domain.SaleAuthenticityCodes;
import com.optimize.elykia.sale.domain.SaleChannel;
import com.optimize.elykia.sale.domain.SaleLinePricing;
import com.optimize.elykia.sale.infrastructure.persistence.CreditRepository;
import com.optimize.elykia.sale.web.dto.PosArticleView;
import com.optimize.elykia.sale.web.dto.PosCashSaleRequest;
import com.optimize.elykia.sale.web.dto.PosCashSaleResponse;
import com.optimize.elykia.sale.web.dto.PosDeliveryView;
import com.optimize.elykia.sale.web.dto.SaleReceiptView;
import com.optimize.elykia.shared.domain.OperationType;
import com.optimize.elykia.shared.security.UserPermissionConstant;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;

/**
 * Vente au comptoir : stock magasin de l'agence, client fiche ou comptoir, paiements multiples.
 * La caisse est indépendante des commerciaux : aucune demande de sortie, aucun stock ni « à verser » de commercial.
 *
 * <p>Règles de remise (rapports exacts) : la remise est portée par chaque ligne ; une remise au ticket est répartie
 * au prorata des montants bruts, arrondie au franc, le reste sur la dernière ligne. Chiffre d'affaires = prix nets ;
 * marge = net − coût d'achat FIFO (connu à la remise magasin) ; la remise est un indicateur à part.</p>
 */
@Service
@Transactional
public class PosCashSaleService {

    static final String HANDOVER = "hasAnyAuthority('ROLE_STOREKEEPER','ROLE_STOREKEEPER_MANAGER','ROLE_STOCK_MANAGEMENT','ROLE_ADMIN')";
    private static final double MONEY_EPSILON = 1.0;

    private final CreditRepository creditRepository;
    private final ClientService clientService;
    private final ArticlesService articlesService;
    private final CreditArticlesService creditArticlesService;
    private final UserService userService;
    private final CashSalesRegisterPort cashSalesRegisterPort;
    private WarehouseStockPort warehouseStockPort;
    private SaleDayClosureService dayClosures;
    private SaleSettings settings;
    private Optional<WarehouseCashSalePricingPort> pricing = Optional.empty();
    private com.optimize.elykia.client.service.ClientSecretaryVerificationGuard secretaryVerificationGuard;
    private org.springframework.context.ApplicationEventPublisher eventPublisher;

    @Autowired(required = false)
    public void setEventPublisher(org.springframework.context.ApplicationEventPublisher eventPublisher) {
        this.eventPublisher = eventPublisher;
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
    public void setDayClosures(SaleDayClosureService dayClosures) {
        this.dayClosures = dayClosures;
    }

    @Autowired(required = false)
    public void setWarehouseStockPort(WarehouseStockPort warehouseStockPort) {
        this.warehouseStockPort = warehouseStockPort;
    }

    @Autowired(required = false)
    public void setSettings(SaleSettings settings) {
        this.settings = settings;
    }

    @Autowired(required = false)
    public void setPricing(WarehouseCashSalePricingPort pricing) {
        this.pricing = Optional.ofNullable(pricing);
    }

    @Autowired(required = false)
    public void setSecretaryVerificationGuard(
            com.optimize.elykia.client.service.ClientSecretaryVerificationGuard secretaryVerificationGuard) {
        this.secretaryVerificationGuard = secretaryVerificationGuard;
    }

    @Transactional(readOnly = true)
    public List<PosArticleView> searchArticles(String query) {
        Long agencyId = requireAgency();
        requireStockPort();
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
        if (cashSalesRegisterPort == null) {
            throw new IllegalStateException("La caisse est indisponible.");
        }
        requireStockPort();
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
        List<CreditArticles> rows = new ArrayList<>();
        List<Double> lineDiscounts = new ArrayList<>();
        for (PosCashSaleRequest.Line line : request.lines()) {
            rows.add(priceLine(line));
            lineDiscounts.add(line.discountAmount() != null ? line.discountAmount() : 0.0);
        }
        double discount = applyDiscounts(rows, lineDiscounts, request.discountAmount(), request.discountReason(), actor);
        rows.forEach(credit.getArticles()::add);
        credit.setDiscountAmount(discount > 0 ? discount : null);
        credit.initializeAsPendingCashSale(LocalDate.now());
        double net = credit.getTotalAmount();
        if (net <= 0) {
            throw new CustomValidationException("Le montant net du ticket doit être positif.");
        }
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
                payments,
                discount);
        publishPayrollTouch(credit);
        return new PosCashSaleResponse(
                credit.getId(),
                credit.getReference(),
                credit.getAuthenticityCode(),
                net,
                clientName,
                true);
    }

    /** Ventes caisse payées que le magasin de l'agence doit remettre au client. */
    @Transactional(readOnly = true)
    @PreAuthorize(HANDOVER)
    public Page<PosDeliveryView> pendingDeliveries(Pageable pageable) {
        return creditRepository.findAwaitingWarehouseDelivery(requireAgency(), pageable)
                .map(credit -> new PosDeliveryView(
                        credit.getId(),
                        credit.getReference(),
                        credit.getAuthenticityCode(),
                        customerName(credit),
                        credit.getBeginDate(),
                        credit.getTotalAmount() != null ? credit.getTotalAmount() : 0.0,
                        lineLabels(credit)));
    }

    /**
     * Remise magasin d'une vente caisse : sortie FIFO de l'agence qui consomme la réservation,
     * coût d'achat réel inscrit sur la ligne (marge exacte), vente soldée.
     */
    @PreAuthorize(HANDOVER)
    public PosDeliveryView deliver(Long saleId) {
        requireStockPort();
        Credit credit = creditRepository.findById(saleId)
                .orElseThrow(() -> new CustomValidationException("Vente introuvable."));
        Long agencyId = requireAgency();
        if (!agencyId.equals(credit.getAgencyId())) {
            throw new CustomValidationException("Cette vente n'appartient pas à l'agence en cours.");
        }
        if (!credit.isCash() || !credit.awaitingWarehouseDelivery()) {
            throw new CustomValidationException("Cette vente comptant n'est pas en attente de remise.");
        }
        String actor = requireActor();
        String beneficiary = customerName(credit);
        for (CreditArticles row : credit.getArticles()) {
            int quantity = row.getQuantity() != null ? row.getQuantity() : 0;
            if (quantity <= 0) {
                continue;
            }
            int reserved = warehouseStockPort.getOpenReservedQuantity(
                    WarehouseReservationType.CASH_SALE, credit.getId(), row.getArticlesId());
            FifoConsumptionResult result = warehouseStockPort.releaseStockWithFifo(
                    agencyId,
                    row.getArticlesId(),
                    quantity,
                    Math.min(reserved, quantity),
                    "CASH_SALE_RELEASE",
                    "CASH_SALE",
                    credit.getId(),
                    credit.getReference(),
                    beneficiary,
                    "Remise vente caisse " + credit.getReference(),
                    actor);
            warehouseStockPort.fulfillReservations(
                    WarehouseReservationType.CASH_SALE, credit.getId(), row.getArticlesId(), quantity, actor);
            if (result != null && result.getQuantityConsumed() > 0) {
                row.setUnitPurchaseCost(result.getAverageUnitCost());
                SaleLinePricing line = row.getSaleLine();
                if (line != null && line.getLineAmount() != null) {
                    line.setLinePurchaseAmount(result.getTotalCost());
                    line.setLineMargin(line.getLineAmount() - result.getTotalCost());
                }
            }
        }
        credit.settleAfterWarehouseDelivery();
        credit.getTotalAmountByCalcul();
        creditRepository.saveAndFlush(credit);
        publishPayrollTouch(credit);
        return new PosDeliveryView(credit.getId(), credit.getReference(), credit.getAuthenticityCode(), beneficiary,
                credit.getBeginDate(), credit.getTotalAmount() != null ? credit.getTotalAmount() : 0.0,
                lineLabels(credit));
    }

    @Transactional(readOnly = true)
    @PreAuthorize("hasAuthority('" + UserPermissionConstant.CASH_REGISTER_SALE + "')")
    public SaleReceiptView verify(String code) {
        String normalized = code == null ? "" : code.trim().toUpperCase(Locale.ROOT);
        if (!SaleAuthenticityCodes.matches(normalized)) {
            return SaleReceiptView.unknown();
        }
        return creditRepository.findByAuthenticityCode(normalized)
                .filter(this::visibleHere)
                .map(this::toReceipt)
                .orElseGet(SaleReceiptView::unknown);
    }

    private CreditArticles priceLine(PosCashSaleRequest.Line line) {
        if (line.articleId() == null || line.quantity() == null || line.quantity() <= 0) {
            throw new CustomValidationException("Chaque ligne doit avoir un article et une quantité.");
        }
        Articles article = articlesService.getById(line.articleId());
        CreditArticles row = new CreditArticles();
        row.setArticles(article);
        row.setQuantity(line.quantity());
        row.setSubstitutedFromArticleId(line.substitutedFromArticleId());
        SalePackMode mode = parsePackMode(line.packMode());
        if (pricing.isPresent()) {
            pricing.get().quoteWarehouse(article, mode, line.packCount(), line.unitsPerPack(), line.quantity())
                    .apply(row);
        } else {
            double unit = article.getSellingPrice();
            double purchase = article.getPurchasePrice();
            row.setUnitPrice(unit);
            row.setUnitPurchaseCost(purchase);
            SaleLinePricing saleLine = row.getSaleLine() != null ? row.getSaleLine() : new SaleLinePricing();
            saleLine.setSalePackMode(SalePackMode.UNIT);
            saleLine.setPackPrice(unit);
            saleLine.setLineAmount(unit * line.quantity());
            saleLine.setLinePurchaseAmount(purchase * line.quantity());
            saleLine.setLineMargin((unit - purchase) * line.quantity());
            row.setSaleLine(saleLine);
        }
        if (grossOf(row) <= 0) {
            throw new CustomValidationException("Prix de vente indisponible pour l'article : " + article.getCommercialName());
        }
        return row;
    }

    /**
     * Applique les remises de ligne puis répartit la remise au ticket. Renvoie la remise totale.
     */
    double applyDiscounts(List<CreditArticles> rows, List<Double> lineDiscounts, Double ticketDiscount,
                          String reason, String actor) {
        double ticket = ticketDiscount != null ? ticketDiscount : 0.0;
        double explicit = lineDiscounts.stream().mapToDouble(Double::doubleValue).sum();
        if (ticket < 0 || lineDiscounts.stream().anyMatch(value -> value < 0)) {
            throw new CustomValidationException("Une remise ne peut pas être négative.");
        }
        if (ticket + explicit <= 0) {
            return 0.0;
        }
        if (!hasAuthority(UserPermissionConstant.CASH_SALE_DISCOUNT)) {
            throw new CustomValidationException("Vous n'avez pas la permission d'accorder une remise à la caisse.");
        }
        if (!StringUtils.hasText(reason)) {
            throw new CustomValidationException("Indiquez le motif de la remise.");
        }
        double[] gross = rows.stream().mapToDouble(PosCashSaleService::grossOf).toArray();
        double[] discounts = new double[rows.size()];
        for (int i = 0; i < rows.size(); i++) {
            discounts[i] = Math.round(lineDiscounts.get(i));
        }
        if (ticket > 0) {
            double totalGross = 0;
            for (int i = 0; i < gross.length; i++) {
                totalGross += Math.max(0, gross[i] - discounts[i]);
            }
            if (totalGross <= 0) {
                throw new CustomValidationException("La remise dépasse le montant du ticket.");
            }
            double roundedTicket = Math.round(ticket);
            double allocated = 0;
            for (int i = 0; i < gross.length; i++) {
                double share = i == gross.length - 1
                        ? roundedTicket - allocated
                        : Math.floor(roundedTicket * Math.max(0, gross[i] - discounts[i]) / totalGross);
                discounts[i] += share;
                allocated += share;
            }
        }
        double maxPercent = settings != null ? settings.discountMaxPercent() : 10.0;
        boolean belowCost = settings != null && settings.allowBelowCost();
        double total = 0;
        for (int i = 0; i < rows.size(); i++) {
            CreditArticles row = rows.get(i);
            double lineDiscount = discounts[i];
            if (lineDiscount <= 0) {
                continue;
            }
            String label = row.getArticles() != null ? row.getArticles().getCommercialName() : "article";
            if (lineDiscount > gross[i] * maxPercent / 100.0 + 0.5) {
                throw new CustomValidationException("La remise sur " + label + " dépasse le plafond de "
                        + formatPercent(maxPercent) + " %.");
            }
            double net = gross[i] - lineDiscount;
            double purchase = purchaseOf(row);
            if (!belowCost && net < purchase) {
                throw new CustomValidationException("La remise sur " + label
                        + " ferait vendre sous le coût d'achat.");
            }
            SaleLinePricing saleLine = row.getSaleLine();
            saleLine.setLineAmount(net);
            saleLine.setLineMargin(net - purchase);
            row.setDiscountAmount(lineDiscount);
            row.setDiscountReason(reason.trim());
            row.setDiscountBy(actor);
            total += lineDiscount;
        }
        return total;
    }

    private static double grossOf(CreditArticles row) {
        SaleLinePricing line = row.getSaleLine();
        if (line != null && line.getLineAmount() != null && line.getLineAmount() > 0) {
            return line.getLineAmount();
        }
        double unit = row.getUnitPrice() != null ? row.getUnitPrice() : 0.0;
        return unit * (row.getQuantity() != null ? row.getQuantity() : 0);
    }

    private static double purchaseOf(CreditArticles row) {
        SaleLinePricing line = row.getSaleLine();
        if (line != null && line.getLinePurchaseAmount() != null) {
            return line.getLinePurchaseAmount();
        }
        double unit = row.getUnitPurchaseCost() != null ? row.getUnitPurchaseCost() : 0.0;
        return unit * (row.getQuantity() != null ? row.getQuantity() : 0);
    }

    private static String formatPercent(double value) {
        return value == Math.rint(value) ? String.valueOf((long) value) : String.valueOf(value);
    }

    private static SalePackMode parsePackMode(String value) {
        if (!StringUtils.hasText(value)) {
            return SalePackMode.UNIT;
        }
        try {
            return SalePackMode.valueOf(value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new CustomValidationException("Conditionnement inconnu : " + value);
        }
    }

    private SaleReceiptView toReceipt(Credit credit) {
        return new SaleReceiptView(
                true,
                null,
                credit.getReference(),
                customerName(credit),
                credit.getBeginDate(),
                credit.getStatus() != null ? credit.getStatus().name() : null,
                credit.getTotalAmount() != null ? credit.getTotalAmount() : 0.0,
                lineLabels(credit),
                credit.getAuthenticityCode());
    }

    private static String customerName(Credit credit) {
        if (StringUtils.hasText(credit.getCounterCustomerName())) {
            return credit.getCounterCustomerName();
        }
        return credit.getClient() != null ? credit.getClient().getFullName() : "Client comptoir";
    }

    private static List<String> lineLabels(Credit credit) {
        List<String> lines = new ArrayList<>();
        if (credit.getArticles() != null) {
            for (CreditArticles row : credit.getArticles()) {
                String label = row.getArticles() != null ? row.getArticles().getCommercialName() : "Article";
                lines.add(row.getQuantity() + " × " + label);
            }
        }
        return lines;
    }

    private boolean visibleHere(Credit credit) {
        Long agencyId = AgencyContext.getCurrentAgencyId();
        return agencyId == null || agencyId.equals(credit.getAgencyId());
    }

    /** Client fiche ou client comptoir. Un client dormant/archivé achète au comptant comme client de passage (Module 6). */
    private String attachBuyer(Credit credit, PosCashSaleRequest request) {
        if (request.clientId() != null) {
            Client client = clientService.getById(request.clientId());
            if (client.isActivationDormant() || client.isActivationArchived()) {
                credit.setCounterCustomerName(client.getFullName());
                credit.setCounterCustomerPhone(client.getPhone());
                credit.setClientType(ClientType.CLIENT);
                return credit.getCounterCustomerName();
            }
            if (secretaryVerificationGuard != null) {
                secretaryVerificationGuard.assertCanValidateOrSell(client);
            }
            credit.setClient(client);
            credit.setClientType(ClientType.CLIENT);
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
        Set<String> allowed = settings != null ? settings.paymentModes() : Set.of("CASH", "FLOOZ", "MIXX_BY_YAS");
        Set<String> used = new LinkedHashSet<>();
        double paid = 0.0;
        List<CashRegisterPaymentLine> lines = new ArrayList<>();
        for (PosCashSaleRequest.Payment payment : request.payments()) {
            String mode = payment.mode() == null ? "" : payment.mode().trim().toUpperCase(Locale.ROOT);
            if (!allowed.contains(mode)) {
                throw new CustomValidationException("Mode de paiement non accepté à la caisse : " + payment.mode());
            }
            double amount = payment.amount() != null ? payment.amount() : 0.0;
            paid += amount;
            used.add(mode);
            lines.add(new CashRegisterPaymentLine(mode, amount, payment.externalReference()));
        }
        if (used.size() > 1 && settings != null && !settings.mixedPaymentAllowed()) {
            throw new CustomValidationException("Le paiement mixte n'est pas autorisé : un seul mode par ticket.");
        }
        if (Math.abs(paid - net) > MONEY_EPSILON) {
            throw new CustomValidationException("La somme des paiements doit couvrir le montant net de la vente.");
        }
        return lines;
    }

    private static boolean hasAuthority(String authority) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        return authentication != null && authentication.getAuthorities().stream()
                .anyMatch(granted -> authority.equals(granted.getAuthority()));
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

    private void publishPayrollTouch(Credit credit) {
        if (eventPublisher == null || credit == null) {
            return;
        }
        LocalDate day = credit.getAccountingDate() != null ? credit.getAccountingDate() : credit.getBeginDate();
        eventPublisher.publishEvent(new com.optimize.elykia.sale.event.SalePayrollTouchEvent(
                this, credit.getCommercialUsername(), day, credit.getReference()));
    }

    private void requireStockPort() {
        if (warehouseStockPort == null) {
            throw new IllegalStateException("Le moteur de stock magasin est indisponible.");
        }
    }

    private Long requireAgency() {
        Long agencyId = AgencyContext.getCurrentAgencyId();
        if (agencyId == null) {
            Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
            if (authentication != null && authentication.getPrincipal() instanceof UserDetailsImpl details) {
                agencyId = details.getAgencyId();
            }
        }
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
