package com.optimize.elykia.sale.application;

import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.common.entities.exception.ResourceNotFoundException;
import com.optimize.common.securities.security.agency.AgencyContext;
import com.optimize.common.securities.security.services.UserService;
import com.optimize.elykia.sale.domain.Credit;
import com.optimize.elykia.sale.domain.CreditArticles;
import com.optimize.elykia.sale.domain.CreditStatus;
import com.optimize.elykia.sale.domain.SaleCancelRequest;
import com.optimize.elykia.sale.domain.SaleCustomerReturn;
import com.optimize.elykia.sale.domain.SaleCustomerReturnLine;
import com.optimize.elykia.sale.domain.SaleDiscountRequest;
import com.optimize.elykia.sale.domain.SaleRefundMode;
import com.optimize.elykia.sale.domain.SaleRequestStatus;
import com.optimize.elykia.sale.domain.SaleSyncDispute;
import com.optimize.elykia.sale.domain.SaleSyncDisputeStatus;
import com.optimize.elykia.sale.infrastructure.persistence.CreditRepository;
import com.optimize.elykia.sale.infrastructure.persistence.SaleCancelRequestRepository;
import com.optimize.elykia.sale.infrastructure.persistence.SaleCustomerReturnRepository;
import com.optimize.elykia.sale.infrastructure.persistence.SaleDiscountRequestRepository;
import com.optimize.elykia.sale.infrastructure.persistence.SaleSyncDisputeRepository;
import com.optimize.elykia.sale.web.dto.SaleCustomerReturnBody;
import com.optimize.elykia.sale.web.dto.SaleDecisionBody;
import com.optimize.elykia.sale.web.dto.SaleDiscountBody;
import com.optimize.elykia.sale.web.dto.SaleRequestView;
import com.optimize.elykia.sale.web.dto.SaleReturnLineBody;
import com.optimize.elykia.sale.web.dto.SaleSyncDisputeBody;
import com.optimize.elykia.sale.web.dto.SaleSyncDisputeView;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
public class SaleRequestService {

    private final CreditRepository credits;
    private final SaleDiscountRequestRepository discounts;
    private final SaleCancelRequestRepository cancellations;
    private final SaleCustomerReturnRepository returns;
    private final SaleSyncDisputeRepository disputes;
    private final CashSaleService cashSales;
    private final UserService users;
    private SaleSettings settings;
    private com.optimize.elykia.inventory.api.WarehouseStockPort warehouseStockPort;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    public void setSettings(SaleSettings settings) {
        this.settings = settings;
    }

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    public void setWarehouseStockPort(com.optimize.elykia.inventory.api.WarehouseStockPort warehouseStockPort) {
        this.warehouseStockPort = warehouseStockPort;
    }

    public SaleRequestService(
            CreditRepository credits,
            SaleDiscountRequestRepository discounts,
            SaleCancelRequestRepository cancellations,
            SaleCustomerReturnRepository returns,
            SaleSyncDisputeRepository disputes,
            CashSaleService cashSales,
            UserService users) {
        this.credits = credits;
        this.discounts = discounts;
        this.cancellations = cancellations;
        this.returns = returns;
        this.disputes = disputes;
        this.cashSales = cashSales;
        this.users = users;
    }

    /**
     * @deprecated la remise n'existe qu'à la caisse, accordée directement au point de vente
     * avec la permission {@code ROLE_CASH_SALE_DISCOUNT}. Plus de demande de remise.
     */
    @Deprecated(since = "2.26.0", forRemoval = true)
    @Transactional
    public SaleRequestView requestDiscount(Long saleId, SaleDiscountBody body) {
        throw new CustomValidationException(
                "La remise se fait à la caisse, au moment de la vente, avec la permission de remise caisse.");
    }

    /** Ancienne demande de remise, conservée pour lecture jusqu'au nettoyage ; plus jamais appelée. */
    @SuppressWarnings("unused")
    private SaleRequestView legacyRequestDiscount(Long saleId, SaleDiscountBody body) {
        Credit sale = requireSale(saleId);
        if (body == null || body.amount() == null || body.amount() <= 0) {
            throw new CustomValidationException("Indiquez le montant de la remise.");
        }
        double total = sale.getTotalAmount() == null ? 0 : sale.getTotalAmount();
        if (body.amount() >= total) {
            throw new CustomValidationException("La remise doit rester inférieure au montant de la vente.");
        }
        if (discounts.existsBySaleIdAndStatus(saleId, SaleRequestStatus.PENDING)) {
            throw new CustomValidationException("Une remise est déjà en attente sur cette vente.");
        }
        SaleDiscountRequest request = new SaleDiscountRequest();
        request.setAgencyId(sale.getAgencyId());
        request.setSaleId(saleId);
        request.setAmount(body.amount());
        request.setReason(requireText(body.reason(), "Indiquez le motif de la remise."));
        request.setStatus(SaleRequestStatus.PENDING);
        request.setRequestedBy(currentUsername());
        request.setRequestedAt(LocalDateTime.now());
        return toView(discounts.save(request), sale.getReference());
    }

    /** @deprecated décide les demandes de remise saisies avant la règle « remise caisse seulement ». */
    @Deprecated(since = "2.26.0", forRemoval = true)
    @Transactional
    public SaleRequestView decideDiscount(Long saleId, Long requestId, SaleDecisionBody body) {
        SaleDiscountRequest request = discounts.findById(requestId)
                .filter(item -> saleId.equals(item.getSaleId()))
                .orElseThrow(() -> new ResourceNotFoundException("resource.not.found"));
        SaleRequestStatus decision = requirePendingDecision(request.getStatus(), request.getRequestedBy(), body);
        if (decision == SaleRequestStatus.APPROVED) {
            Credit sale = requireSale(saleId);
            double remaining = sale.getTotalAmountRemaining() == null ? 0 : sale.getTotalAmountRemaining();
            if (remaining + 0.5 < request.getAmount()) {
                throw new CustomValidationException("Le reste dû ne couvre plus cette remise.");
            }
            double already = sale.getDiscountAmount() == null ? 0 : sale.getDiscountAmount();
            sale.setDiscountAmount(already + request.getAmount());
            sale.setTotalAmount(sale.getTotalAmount() - request.getAmount());
            sale.setTotalAmountRemaining(Math.max(0, remaining - request.getAmount()));
            refreshRemainingDays(sale);
            credits.save(sale);
        }
        stamp(request, decision, body.note());
        return toView(discounts.save(request), referenceOf(saleId));
    }

    @Transactional
    public SaleRequestView requestCancellation(Long saleId, String reason) {
        Credit sale = requireSale(saleId);
        if (sale.getStatus() == CreditStatus.CANCELLED) {
            throw new CustomValidationException("Cette vente est déjà annulée.");
        }
        if (cancellations.existsBySaleIdAndStatus(saleId, SaleRequestStatus.PENDING)) {
            throw new CustomValidationException("Une annulation est déjà en attente sur cette vente.");
        }
        SaleCancelRequest request = new SaleCancelRequest();
        request.setAgencyId(sale.getAgencyId());
        request.setSaleId(saleId);
        request.setReason(requireText(reason, "Indiquez le motif de l'annulation."));
        request.setStatus(SaleRequestStatus.PENDING);
        request.setRequestedBy(currentUsername());
        request.setRequestedAt(LocalDateTime.now());
        return toView(cancellations.save(request), sale.getReference());
    }

    @Transactional
    public SaleRequestView decideCancellation(Long saleId, Long requestId, SaleDecisionBody body) {
        SaleCancelRequest request = cancellations.findById(requestId)
                .filter(item -> saleId.equals(item.getSaleId()))
                .orElseThrow(() -> new ResourceNotFoundException("resource.not.found"));
        SaleRequestStatus decision = requirePendingDecision(request.getStatus(), request.getRequestedBy(), body);
        if (decision == SaleRequestStatus.APPROVED) {
            applyCancellation(requireSale(saleId));
        }
        request.setStatus(decision);
        request.setDecidedBy(currentUsername());
        request.setDecidedAt(LocalDateTime.now());
        request.setDecisionNote(blankToNull(body.note()));
        return toView(cancellations.save(request), null);
    }

    @Transactional
    public SaleRequestView requestReturn(Long saleId, SaleCustomerReturnBody body) {
        Credit sale = requireSale(saleId);
        if (settings == null || !settings.customerExchangeEnabled()) {
            throw new CustomValidationException(
                    "Les retours clients ne sont pas acceptés : aucun remboursement, et l'échange n'est pas activé.");
        }
        if (body == null || body.lines() == null || body.lines().isEmpty()) {
            throw new CustomValidationException("Indiquez les articles défectueux à échanger.");
        }
        SaleRefundMode mode = parseRefundMode(body.refundMode());
        returnedAmount(sale, body.lines());
        double amount = 0.0;
        if (returns.existsBySaleIdAndStatus(saleId, SaleRequestStatus.PENDING)) {
            throw new CustomValidationException("Un échange est déjà en attente sur cette vente.");
        }
        SaleCustomerReturn request = new SaleCustomerReturn();
        request.setAgencyId(sale.getAgencyId());
        request.setSaleId(saleId);
        request.setReason(requireText(body.reason(), "Indiquez le motif de l'échange."));
        request.setRefundMode(mode);
        request.setCreditNoteAmount(amount);
        request.setStatus(SaleRequestStatus.PENDING);
        request.setRequestedBy(currentUsername());
        request.setRequestedAt(LocalDateTime.now());
        for (SaleReturnLineBody line : body.lines()) {
            SaleCustomerReturnLine stored = new SaleCustomerReturnLine();
            stored.setCustomerReturn(request);
            stored.setArticleId(line.articleId());
            stored.setQuantity(line.quantity());
            request.getLines().add(stored);
        }
        return toReturnView(returns.save(request), sale.getReference());
    }

    @Transactional
    public SaleRequestView decideReturn(Long saleId, Long requestId, SaleDecisionBody body) {
        SaleCustomerReturn request = returns.findById(requestId)
                .filter(item -> saleId.equals(item.getSaleId()))
                .orElseThrow(() -> new ResourceNotFoundException("resource.not.found"));
        SaleRequestStatus decision = requirePendingDecision(request.getStatus(), request.getRequestedBy(), body);
        if (decision == SaleRequestStatus.APPROVED) {
            applyReturn(requireSale(saleId), request);
        }
        request.setStatus(decision);
        request.setDecidedBy(currentUsername());
        request.setDecidedAt(LocalDateTime.now());
        request.setDecisionNote(blankToNull(body.note()));
        return toReturnView(returns.save(request), null);
    }

    @Transactional(readOnly = true)
    public List<SaleRequestView> listDiscounts(SaleRequestStatus status) {
        return discounts(status).stream().map(item -> toView(item, referenceOf(item.getSaleId()))).toList();
    }

    @Transactional(readOnly = true)
    public List<SaleRequestView> listCancellations(SaleRequestStatus status) {
        return cancellations(status).stream().map(item -> toView(item, referenceOf(item.getSaleId()))).toList();
    }

    @Transactional(readOnly = true)
    public List<SaleRequestView> listReturns(SaleRequestStatus status) {
        return customerReturns(status).stream().map(item -> toReturnView(item, referenceOf(item.getSaleId()))).toList();
    }

    @Transactional
    public SaleSyncDisputeView openDispute(SaleSyncDisputeBody body) {
        if (body == null || body.saleReference() == null || body.saleReference().isBlank()) {
            throw new CustomValidationException("Indiquez la référence de la vente refusée.");
        }
        SaleSyncDispute dispute = new SaleSyncDispute();
        dispute.setAgencyId(body.agencyId() != null ? body.agencyId() : AgencyContext.getCurrentAgencyId());
        dispute.setSaleReference(body.saleReference().trim());
        dispute.setCommercialUsername(blankToNull(body.commercialUsername()));
        dispute.setReason(requireText(body.reason(), "Indiquez le motif du refus."));
        dispute.setPayload(blankToNull(body.payload()));
        dispute.setStatus(SaleSyncDisputeStatus.OPEN);
        dispute.setOpenedAt(LocalDateTime.now());
        return toDispute(disputes.save(dispute));
    }

    @Transactional
    public SaleSyncDisputeView decideDispute(Long disputeId, String decision, String note) {
        SaleSyncDispute dispute = disputes.findById(disputeId)
                .orElseThrow(() -> new ResourceNotFoundException("resource.not.found"));
        if (dispute.getStatus() != SaleSyncDisputeStatus.OPEN) {
            throw new CustomValidationException("Ce litige est déjà traité.");
        }
        Long agencyId = AgencyContext.getCurrentAgencyId();
        if (agencyId != null && dispute.getAgencyId() != null && !agencyId.equals(dispute.getAgencyId())) {
            throw new ResourceNotFoundException("resource.not.found");
        }
        SaleSyncDisputeStatus next = "ACCEPTED".equalsIgnoreCase(decision)
                ? SaleSyncDisputeStatus.ACCEPTED
                : "REJECTED".equalsIgnoreCase(decision) ? SaleSyncDisputeStatus.REJECTED : null;
        if (next == null) {
            throw new CustomValidationException("Décision attendue : ACCEPTED ou REJECTED.");
        }
        dispute.setStatus(next);
        dispute.setDecidedBy(currentUsername());
        dispute.setDecidedAt(LocalDateTime.now());
        dispute.setDecisionNote(blankToNull(note));
        return toDispute(disputes.save(dispute));
    }

    @Transactional(readOnly = true)
    public List<SaleSyncDisputeView> listDisputes(SaleSyncDisputeStatus status) {
        SaleSyncDisputeStatus filter = status == null ? SaleSyncDisputeStatus.OPEN : status;
        Long agencyId = AgencyContext.getCurrentAgencyId();
        List<SaleSyncDispute> rows = agencyId == null
                ? disputes.findByStatusOrderByIdDesc(filter)
                : disputes.findByStatusAndAgencyIdOrderByIdDesc(filter, agencyId);
        return rows.stream().map(this::toDispute).toList();
    }

    private void applyCancellation(Credit sale) {
        if (sale.isCash() && sale.awaitingWarehouseDelivery() && sale.getStatus() == CreditStatus.VALIDATED) {
            cashSales.cancelPendingCashSale(sale.getId());
            return;
        }
        if (sale.getStatus() == CreditStatus.CREATED || sale.getStatus() == CreditStatus.VALIDATED) {
            sale.setStatus(CreditStatus.CANCELLED);
            sale.setTotalAmountRemaining(0.0);
            sale.setRemainingDaysCount(0);
            credits.save(sale);
            return;
        }
        throw new CustomValidationException("Cette vente a déjà commencé. Demandez un retour client.");
    }

    /**
     * Échange à l'identique. Vente caisse : l'article rendu entre au magasin puis part en quarantaine,
     * le remplaçant sort du même magasin en FIFO. Vente d'un commercial : le commercial remplace l'article
     * depuis son stock ; l'article défectueux compte à sa place et revient au magasin par son retour contrôlé
     * (ventilé « abîmé »). Aucun mouvement d'argent : chiffre d'affaires et reste dû inchangés.
     */
    private void applyReturn(Credit sale, SaleCustomerReturn request) {
        if (request.getRefundMode() == SaleRefundMode.EXCHANGE) {
            applyExchange(sale, request);
            return;
        }
        double amount = request.getCreditNoteAmount() == null ? 0 : request.getCreditNoteAmount();
        if (request.getRefundMode() == SaleRefundMode.CREDIT_NOTE) {
            double remaining = sale.getTotalAmountRemaining() == null ? 0 : sale.getTotalAmountRemaining();
            if (remaining <= 0.5) {
                throw new CustomValidationException("Il n'y a plus de reste dû. Demandez un remboursement caisse.");
            }
            sale.setTotalAmount(Math.max(0, (sale.getTotalAmount() == null ? 0 : sale.getTotalAmount()) - Math.min(amount, remaining)));
            sale.setTotalAmountRemaining(Math.max(0, remaining - amount));
            refreshRemainingDays(sale);
            credits.save(sale);
            return;
        }
        if (!sale.isCash()) {
            throw new CustomValidationException("Le remboursement caisse concerne une vente au comptoir.");
        }
    }

    private void applyExchange(Credit sale, SaleCustomerReturn request) {
        if (!sale.isCash() || sale.awaitingWarehouseDelivery()) {
            return;
        }
        if (warehouseStockPort == null) {
            throw new IllegalStateException("Le moteur de stock magasin est indisponible.");
        }
        Map<Long, CreditArticles> sold = new HashMap<>();
        for (CreditArticles line : sale.getArticles()) {
            if (line.getArticles() != null) {
                sold.put(line.getArticles().getId(), line);
            }
        }
        String actor = currentUsername();
        String reference = sale.getReference();
        for (SaleCustomerReturnLine line : request.getLines()) {
            CreditArticles soldLine = sold.get(line.getArticleId());
            if (soldLine == null) {
                continue;
            }
            int quantity = line.getQuantity() != null ? line.getQuantity() : 0;
            Double cost = soldLine.getUnitPurchaseCost();
            warehouseStockPort.enterStockWithFifo(sale.getAgencyId(), line.getArticleId(), quantity, cost,
                    "CUSTOMER_EXCHANGE_IN", "CUSTOMER_EXCHANGE", request.getId(), reference, null,
                    "Article défectueux rendu (échange)", actor);
            warehouseStockPort.moveToQuarantine(sale.getAgencyId(), soldLine.getArticles(), quantity, cost,
                    "CUSTOMER_EXCHANGE", request.getId(), reference, "Article défectueux rendu (échange)", actor);
            warehouseStockPort.releaseStockWithFifo(sale.getAgencyId(), line.getArticleId(), quantity, 0,
                    "CUSTOMER_EXCHANGE_OUT", "CUSTOMER_EXCHANGE", request.getId(), reference, null,
                    "Article de remplacement (échange)", actor);
        }
    }

    private double returnedAmount(Credit sale, List<SaleReturnLineBody> lines) {
        Map<Long, CreditArticles> sold = new HashMap<>();
        if (sale.getArticles() != null) {
            for (CreditArticles line : sale.getArticles()) {
                if (line.getArticles() != null && line.getArticles().getId() != null) {
                    sold.put(line.getArticles().getId(), line);
                }
            }
        }
        double amount = 0;
        for (SaleReturnLineBody line : lines) {
            if (line.articleId() == null || line.quantity() == null || line.quantity() <= 0) {
                throw new CustomValidationException("Chaque ligne de retour a un article et une quantité.");
            }
            CreditArticles soldLine = sold.get(line.articleId());
            if (soldLine == null || soldLine.getQuantity() == null || line.quantity() > soldLine.getQuantity()) {
                throw new CustomValidationException("La quantité retournée dépasse la quantité vendue.");
            }
            double unit = soldLine.getUnitPrice() == null ? 0 : soldLine.getUnitPrice();
            amount += unit * line.quantity();
        }
        return amount;
    }

    private SaleRequestStatus requirePendingDecision(SaleRequestStatus current, String requestedBy, SaleDecisionBody body) {
        if (current != SaleRequestStatus.PENDING) {
            throw new CustomValidationException("Cette demande est déjà traitée.");
        }
        if (requestedBy != null && requestedBy.equalsIgnoreCase(currentUsername())) {
            throw new CustomValidationException("Vous ne pouvez pas décider de votre propre demande.");
        }
        if (body == null || body.decision() == null) {
            throw new CustomValidationException("Décision attendue : APPROVED ou REJECTED.");
        }
        if ("APPROVED".equalsIgnoreCase(body.decision())) {
            return SaleRequestStatus.APPROVED;
        }
        if ("REJECTED".equalsIgnoreCase(body.decision())) {
            return SaleRequestStatus.REJECTED;
        }
        throw new CustomValidationException("Décision attendue : APPROVED ou REJECTED.");
    }

    private void stamp(SaleDiscountRequest request, SaleRequestStatus decision, String note) {
        request.setStatus(decision);
        request.setDecidedBy(currentUsername());
        request.setDecidedAt(LocalDateTime.now());
        request.setDecisionNote(blankToNull(note));
    }

    private List<SaleDiscountRequest> discounts(SaleRequestStatus status) {
        SaleRequestStatus filter = status == null ? SaleRequestStatus.PENDING : status;
        Long agencyId = AgencyContext.getCurrentAgencyId();
        return agencyId == null
                ? discounts.findByStatusOrderByIdDesc(filter)
                : discounts.findByStatusAndAgencyIdOrderByIdDesc(filter, agencyId);
    }

    private List<SaleCancelRequest> cancellations(SaleRequestStatus status) {
        SaleRequestStatus filter = status == null ? SaleRequestStatus.PENDING : status;
        Long agencyId = AgencyContext.getCurrentAgencyId();
        return agencyId == null
                ? cancellations.findByStatusOrderByIdDesc(filter)
                : cancellations.findByStatusAndAgencyIdOrderByIdDesc(filter, agencyId);
    }

    private List<SaleCustomerReturn> customerReturns(SaleRequestStatus status) {
        SaleRequestStatus filter = status == null ? SaleRequestStatus.PENDING : status;
        Long agencyId = AgencyContext.getCurrentAgencyId();
        return agencyId == null
                ? returns.findByStatusOrderByIdDesc(filter)
                : returns.findByStatusAndAgencyIdOrderByIdDesc(filter, agencyId);
    }

    private static void refreshRemainingDays(Credit sale) {
        double stake = sale.getDailyStake() == null ? 0 : sale.getDailyStake();
        double left = sale.getTotalAmountRemaining() == null ? 0 : sale.getTotalAmountRemaining();
        if (stake <= 0.5 || left <= 0.5) {
            sale.setRemainingDaysCount(0);
            return;
        }
        sale.setRemainingDaysCount((int) Math.ceil(left / stake));
    }

    private Credit requireSale(Long saleId) {
        Credit sale = credits.findById(saleId).orElseThrow(() -> new ResourceNotFoundException("resource.not.found"));
        Long agencyId = AgencyContext.getCurrentAgencyId();
        if (agencyId != null && sale.getAgencyId() != null && !agencyId.equals(sale.getAgencyId())) {
            throw new ResourceNotFoundException("resource.not.found");
        }
        return sale;
    }

    private String referenceOf(Long saleId) {
        return credits.findById(saleId).map(Credit::getReference).orElse(null);
    }

    private String currentUsername() {
        if (users.getCurrentUser() == null || users.getCurrentUser().getUsername() == null) {
            throw new CustomValidationException("Utilisateur introuvable.");
        }
        return users.getCurrentUser().getUsername();
    }

    private static String requireText(String value, String message) {
        if (value == null || value.isBlank()) {
            throw new CustomValidationException(message);
        }
        return value.trim();
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private static SaleRefundMode parseRefundMode(String value) {
        if (value == null || value.isBlank() || "EXCHANGE".equalsIgnoreCase(value)) {
            return SaleRefundMode.EXCHANGE;
        }
        throw new CustomValidationException("Pas de remboursement ni d'avoir : seul l'échange est possible.");
    }

    private static SaleRequestView toView(SaleDiscountRequest request, String reference) {
        return new SaleRequestView("DISCOUNT", request.getId(), request.getSaleId(), reference, request.getAmount(),
                null, request.getReason(), request.getStatus().name(), request.getRequestedBy(), request.getRequestedAt());
    }

    private static SaleRequestView toView(SaleCancelRequest request, String reference) {
        return new SaleRequestView("CANCELLATION", request.getId(), request.getSaleId(), reference, null,
                null, request.getReason(), request.getStatus().name(), request.getRequestedBy(), request.getRequestedAt());
    }

    private static SaleRequestView toReturnView(SaleCustomerReturn request, String reference) {
        return new SaleRequestView("RETURN", request.getId(), request.getSaleId(), reference, request.getCreditNoteAmount(),
                request.getRefundMode().name(), request.getReason(), request.getStatus().name(),
                request.getRequestedBy(), request.getRequestedAt());
    }

    private SaleSyncDisputeView toDispute(SaleSyncDispute dispute) {
        return new SaleSyncDisputeView(dispute.getId(), dispute.getSaleReference(), dispute.getCommercialUsername(),
                dispute.getReason(), dispute.getStatus().name(), dispute.getOpenedAt(), dispute.getDecisionNote());
    }
}
