package com.optimize.elykia.tontine.application;

import com.optimize.common.entities.enums.State;
import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.common.entities.exception.ResourceNotFoundException;
import com.optimize.elykia.inventory.domain.Articles;
import com.optimize.elykia.inventory.infrastructure.persistence.ArticlesRepository;
import com.optimize.elykia.inventory.domain.PackOperation;
import com.optimize.elykia.tontine.domain.*;
import com.optimize.elykia.tontine.infrastructure.persistence.*;
import com.optimize.elykia.tontine.web.dto.TontinePackDtos;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Moteurs de suivi de collecte, prévision des besoins, substitutions d'articles, règlement pack+argent
 * et tableau de bord analytique des Packs Tontine (Lot 3.2 : RG-16 à RG-31, RG-42, RG-44 à RG-46).
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class TontinePackTrackingAndDeliveryService {

    private final TontinePackRepository packRepository;
    private final TontineMemberRepository memberRepository;
    private final TontineSessionRepository sessionRepository;
    private final TontineDeliveryRepository deliveryRepository;
    private final TontinePackSubstitutionRequestRepository substitutionRepository;
    private final TontinePackNeedSnapshotRepository needSnapshotRepository;
    private final ArticlesRepository articlesRepository;
    private final TontineProjectedBalanceCalculator projectedBalanceCalculator;
    private final TontineSettings settings;
    private final Clock clock;

    private com.optimize.elykia.inventory.api.WarehouseStockPort warehouseStockPort;

    private TontineMemberPackRepository memberPackRepository;
    private TontinePackChoiceService choiceService;

    @org.springframework.beans.factory.annotation.Autowired
    public void setChoiceSupport(TontineMemberPackRepository memberPackRepository,
                                 TontinePackChoiceService choiceService) {
        this.memberPackRepository = memberPackRepository;
        this.choiceService = choiceService;
    }

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    public void setWarehouseStockPort(com.optimize.elykia.inventory.api.WarehouseStockPort warehouseStockPort) {
        this.warehouseStockPort = warehouseStockPort;
    }

    /**
     * Suivi de collecte des membres inscrits en formule Pack (RG-16 à RG-19, CH-05 A).
     * Trie les membres « En retard » (`BEHIND`) en tête pour prioriser la tournée terrain (PU-07).
     */
    public List<TontinePackDtos.MemberProgressRow> listMemberProgress(
            Long sessionId, Long agencyId, String commercialUsername, Long packId) {
        Long resolvedSession = resolveSessionId(sessionId);
        if (resolvedSession == null) {
            return List.of();
        }
        Map<Long, TontinePack> packsById = new HashMap<>();
        for (TontinePack p : packRepository.findByTontineSessionIdOrderByPackPriceAsc(resolvedSession)) {
            packsById.put(p.getId(), p);
        }

        List<TontinePackDtos.MemberProgressRow> rows = new ArrayList<>();
        for (TontineMember member : memberRepository.findByTontineSessionIdAndState(resolvedSession, State.ENABLED)) {
            if (member.getTontinePackId() == null) {
                continue;
            }
            if (packId != null && !packId.equals(member.getTontinePackId())) {
                continue;
            }
            if (agencyId != null && (member.getClient() == null || !agencyId.equals(member.getClient().getAgencyId()))) {
                continue;
            }
            String commercial = member.getClient() != null
                    ? (StringUtils.hasText(member.getClient().getTontineCollector())
                    ? member.getClient().getTontineCollector()
                    : member.getClient().getCollector())
                    : null;
            if (StringUtils.hasText(commercialUsername)
                    && (commercial == null || !commercialUsername.equalsIgnoreCase(commercial))) {
                continue;
            }
            TontinePack pack = packsById.get(member.getTontinePackId());
            if (pack == null) {
                continue;
            }
            rows.add(buildProgressRow(member, pack, commercial));
        }

        rows.sort(Comparator
                .comparingInt((TontinePackDtos.MemberProgressRow r) -> statusPriority(r.status()))
                .thenComparing(TontinePackDtos.MemberProgressRow::shortfall, Comparator.reverseOrder()));
        return rows;
    }

    /**
     * Calcul en lecture seule des besoins en articles (utilisé par {@code GET /needs}, n'écrit rien en base).
     * Exclut les membres déjà livrés ou soldés sans livraison et charge les articles en lot (sans N+1).
     */
    public List<TontinePackDtos.NeedArticleRow> computeNeedsReadOnly(Long sessionId, Long agencyId) {
        return computeNeedsInternal(sessionId, agencyId, false);
    }

    /**
     * Calcule et enregistre l'instantané quotidien des besoins en articles pour les packs (RG-31, {@code POST /needs/refresh}).
     */
    @Transactional
    public List<TontinePackDtos.NeedArticleRow> computeAndSaveNeeds(Long sessionId, Long agencyId) {
        return computeNeedsInternal(sessionId, agencyId, true);
    }

    private List<TontinePackDtos.NeedArticleRow> computeNeedsInternal(Long sessionId, Long agencyId, boolean persist) {
        Long resolvedSession = resolveSessionId(sessionId);
        if (resolvedSession == null) {
            return List.of();
        }
        Map<Long, TontinePack> packsById = new HashMap<>();
        for (TontinePack p : packRepository.findByTontineSessionIdOrderByPackPriceAsc(resolvedSession)) {
            packsById.put(p.getId(), p);
        }

        Map<Long, int[]> qtyByArticle = new LinkedHashMap<>(); // [maxQty, probableQty]
        Map<Long, String> namesByArticle = new HashMap<>();

        List<TontineMember> followers = memberRepository
                .findByTontineSessionIdAndState(resolvedSession, State.ENABLED).stream()
                .filter(member -> member.getTontinePackId() != null)
                // Exclure les membres déjà livrés ou soldés sans livraison pour ne pas surestimer les besoins.
                .filter(member -> !isAlreadyDeliveredOrSettled(member))
                .filter(member -> agencyId == null
                        || (member.getClient() != null && agencyId.equals(member.getClient().getAgencyId())))
                .toList();
        Map<Long, List<TontineMemberPack>> linksByMember = memberPackRepository == null || followers.isEmpty()
                ? new HashMap<>()
                : memberPackRepository.findByTontineMemberIdInAndEndedAtIsNull(
                        followers.stream().map(TontineMember::getId).toList()).stream()
                .collect(Collectors.groupingBy(TontineMemberPack::getTontineMemberId));
        Map<TontinePackChoiceService.ChoiceKey, TontineMemberPackChoice> choices = choiceService == null ? Map.of()
                : choiceService.choicesByPackAndItem(linksByMember.values().stream()
                .flatMap(List::stream)
                .map(TontineMemberPack::getId)
                .toList());

        for (TontineMember member : followers) {
            List<TontineMemberPack> links = linksByMember.getOrDefault(member.getId(), List.of());
            // Un membre sans ligne de pack suivi (données anciennes) garde son pack principal.
            List<Long> packIds = links.isEmpty()
                    ? List.of(member.getTontinePackId())
                    : links.stream().map(TontineMemberPack::getPackId).toList();
            for (Long followedPackId : packIds) {
                TontinePack pack = packsById.get(followedPackId);
                if (pack == null) {
                    continue;
                }
                TontinePackProgressStatus status = evaluateProgressStatus(member, pack);
                boolean probable = status == TontinePackProgressStatus.PACK_REACHED
                        || status == TontinePackProgressStatus.ON_TRACK;
                Long linkId = links.stream()
                        .filter(link -> link.getPackId().equals(followedPackId))
                        .map(TontineMemberPack::getId)
                        .findFirst()
                        .orElse(null);

                for (TontinePackItem item : pack.getItems()) {
                    int units = item.getQuantity() * Math.max(1, item.getUnitsPerPack());
                    // Deux membres partagent le même poste : le choix se lit sur le pack suivi de chacun.
                    TontineMemberPackChoice choice = choices.get(new TontinePackChoiceService.ChoiceKey(linkId, item.getId()));
                    Long articleId = choice != null ? choice.getChosenArticleId() : item.getArticleId();
                    int[] agg = qtyByArticle.computeIfAbsent(articleId, k -> new int[2]);
                    agg[0] += units;
                    if (probable) {
                        agg[1] += units;
                    }
                    namesByArticle.putIfAbsent(articleId,
                            choice != null ? choice.getChosenArticleName() : item.getArticleName());
                }
            }
        }

        // Chargement en lot des articles (zéro N+1).
        Map<Long, Articles> articlesById = new HashMap<>();
        if (!qtyByArticle.isEmpty()) {
            articlesRepository.findAllById(qtyByArticle.keySet()).forEach(a -> articlesById.put(a.getId(), a));
        }

        LocalDate today = LocalDate.now(clock);
        LocalDateTime now = LocalDateTime.now(clock);
        List<TontinePackDtos.NeedArticleRow> result = new ArrayList<>();

        for (Map.Entry<Long, int[]> entry : qtyByArticle.entrySet()) {
            Long articleId = entry.getKey();
            int maxQty = entry.getValue()[0];
            int probableQty = entry.getValue()[1];
            Articles article = articlesById.get(articleId);
            int warehouseAvail = resolveWarehouseAvailable(agencyId, articleId);
            int toBuy = Math.max(0, probableQty - warehouseAvail);

            if (persist) {
                TontinePackNeedSnapshot snap = needSnapshotRepository
                        .findBySnapshotDateAndSessionIdAndAgencyIdAndArticleId(today, resolvedSession, agencyId, articleId)
                        .orElseGet(TontinePackNeedSnapshot::new);
                snap.setSnapshotDate(today);
                snap.setSessionId(resolvedSession);
                snap.setAgencyId(agencyId);
                snap.setArticleId(articleId);
                snap.setMaxQty(maxQty);
                snap.setProbableQty(probableQty);
                snap.setWarehouseAvailable(warehouseAvail);
                snap.setCommercialTontineStock(0);
                snap.setPendingPoQty(0);
                snap.setToBuyQty(toBuy);
                snap.setComputedAt(now);
                needSnapshotRepository.save(snap);
            }

            result.add(new TontinePackDtos.NeedArticleRow(
                    today, resolvedSession, agencyId, articleId,
                    namesByArticle.getOrDefault(articleId, "Article #" + articleId),
                    maxQty, probableQty, warehouseAvail, 0, 0, toBuy));
        }

        result.sort(Comparator.comparingInt(TontinePackDtos.NeedArticleRow::toBuyQty).reversed());
        return result;
    }

    /**
     * Tableau de bord analytique & comparaison Packs vs formule libre (RG-44 à RG-46), cloisonné par agence si applicable.
     */
    /** Bilan filtré par opération (RG-80) : aucune vente crédit ou comptant n'existe, leur bilan est vide. */
    public TontinePackDtos.PackDashboardView buildDashboard(
            Long sessionId, Long agencyId, boolean includeFinancials, PackOperation operation) {
        if (operation != null && operation != PackOperation.TONTINE) {
            return new TontinePackDtos.PackDashboardView(
                    null, 0, 0, 0, 0, 0, 0, 0,
                    TontineMoney.ZERO, TontineMoney.ZERO, includeFinancials ? TontineMoney.ZERO : null, List.of());
        }
        return buildDashboard(sessionId, agencyId, includeFinancials);
    }

    public TontinePackDtos.PackDashboardView buildDashboard(Long sessionId, Long agencyId, boolean includeFinancials) {
        Long resolvedSession = resolveSessionId(sessionId);
        if (resolvedSession == null) {
            return new TontinePackDtos.PackDashboardView(
                    null, 0, 0, 0, 0, 0, 0, 0,
                    TontineMoney.ZERO, TontineMoney.ZERO, includeFinancials ? TontineMoney.ZERO : null, List.of());
        }
        List<TontinePack> packs = packRepository.findByTontineSessionIdOrderByPackPriceAsc(resolvedSession).stream()
                .filter(p -> agencyId == null || p.isAvailableForAgency(agencyId))
                .toList();
        List<TontineMember> members = memberRepository.findByTontineSessionIdAndState(resolvedSession, State.ENABLED).stream()
                .filter(m -> agencyId == null || (m.getClient() != null && agencyId.equals(m.getClient().getAgencyId())))
                .toList();

        Map<Long, TontinePack> packsById = new HashMap<>();
        long publishedCount = 0;
        for (TontinePack p : packs) {
            packsById.put(p.getId(), p);
            if (p.getStatus() == TontinePackStatus.PUBLISHED) {
                publishedCount++;
            }
        }

        long packMembers = 0;
        long freeMembers = 0;
        long reached = 0;
        long onTrack = 0;
        long behind = 0;
        Map<Long, Integer> enrolledInScope = new HashMap<>();

        for (TontineMember m : members) {
            if (m.getTontinePackId() != null && packsById.containsKey(m.getTontinePackId())) {
                packMembers++;
                enrolledInScope.merge(m.getTontinePackId(), 1, Integer::sum);
                TontinePackProgressStatus st = evaluateProgressStatus(m, packsById.get(m.getTontinePackId()));
                if (st == TontinePackProgressStatus.PACK_REACHED) {
                    reached++;
                } else if (st == TontinePackProgressStatus.ON_TRACK) {
                    onTrack++;
                } else {
                    behind++;
                }
            } else {
                freeMembers++;
            }
        }

        BigDecimal totalRevenue = TontineMoney.ZERO;
        BigDecimal totalDiscount = TontineMoney.ZERO;
        BigDecimal totalMargin = TontineMoney.ZERO;
        List<TontinePackDtos.PackBreakdownRow> breakdown = new ArrayList<>();

        for (TontinePack p : packs) {
            int scopedCount = agencyId != null ? enrolledInScope.getOrDefault(p.getId(), 0) : p.getEnrolledCount();
            BigDecimal count = BigDecimal.valueOf(scopedCount);
            BigDecimal rev = p.getPackPrice().multiply(count).setScale(2, RoundingMode.HALF_UP);
            BigDecimal disc = p.getDiscountAmount().multiply(count).setScale(2, RoundingMode.HALF_UP);
            BigDecimal marg = p.getEstimatedMargin().multiply(count).setScale(2, RoundingMode.HALF_UP);
            totalRevenue = totalRevenue.add(rev);
            totalDiscount = totalDiscount.add(disc);
            totalMargin = totalMargin.add(marg);
            breakdown.add(new TontinePackDtos.PackBreakdownRow(
                    p.getId(), p.getCode(), p.getName(), p.getStatus(),
                    scopedCount, p.getQuota(), p.getPackPrice(), p.getRetailValue(),
                    rev, disc, includeFinancials ? marg : null));
        }

        return new TontinePackDtos.PackDashboardView(
                resolvedSession,
                packs.size(),
                publishedCount,
                packMembers,
                freeMembers,
                reached,
                onTrack,
                behind,
                totalRevenue,
                totalDiscount,
                includeFinancials ? totalMargin : null,
                breakdown);
    }

    private TontinePackSurplusService packSurplusService;

    @org.springframework.beans.factory.annotation.Autowired
    public void setPackSurplusService(TontinePackSurplusService packSurplusService) {
        this.packSurplusService = packSurplusService;
    }

    /**
     * Prévisualisation du règlement remise « pack + argent » ou complément requis (CH-06, CH-07, RG-26).
     */
    public TontinePackDtos.PackHandoverSettlementPreview previewHandoverSettlement(Long memberId, Long callerAgencyId) {
        TontineMember member = memberRepository.findById(memberId)
                .orElseThrow(() -> new ResourceNotFoundException("Membre introuvable : " + memberId));
        assertMemberAgency(member, callerAgencyId);
        if (member.getTontinePackId() == null) {
            throw new CustomValidationException("Ce membre est en formule libre (aucun pack rattaché).");
        }
        TontinePack pack = packRepository.findById(member.getTontinePackId())
                .orElseThrow(() -> new ResourceNotFoundException("Pack introuvable : " + member.getTontinePackId()));
        BigDecimal available = member.getAvailableContribution() != null ? member.getAvailableContribution() : TontineMoney.ZERO;
        List<TontinePackDtos.PackBalanceLine> lines = packSurplusService != null
                ? packSurplusService.balance(member, available) : List.of();
        BigDecimal packPrice = lines.isEmpty() ? pack.getPackPrice()
                : lines.stream().map(TontinePackDtos.PackBalanceLine::packPrice)
                        .reduce(TontineMoney.ZERO, BigDecimal::add);
        BigDecimal surplus = available.compareTo(packPrice) > 0 ? available.subtract(packPrice) : TontineMoney.ZERO;
        BigDecimal topup = packPrice.compareTo(available) > 0 ? packPrice.subtract(available) : TontineMoney.ZERO;
        return new TontinePackDtos.PackHandoverSettlementPreview(
                member.getId(), pack.getId(), pack.getName(), packPrice, available,
                surplus.setScale(2, RoundingMode.HALF_UP),
                topup.setScale(2, RoundingMode.HALF_UP),
                packSurplusService != null && TontineMoney.isPositive(
                        packSurplusService.cashAmount(member, new TontineDelivery(), available))
                        ? "CASH" : "ACCOUNT",
                lines);
    }

    /**
     * Demande de substitution d'un article d'une livraison pack (PU-12, RG-28, CH-11).
     * Contrôle le statut non livré, la présence de l'article d'origine dans la livraison, l'agence et le stock remplaçant.
     */
    private TontineNotifier notifier;

    @org.springframework.beans.factory.annotation.Autowired
    public void setNotifier(TontineNotifier notifier) {
        this.notifier = notifier;
    }

    @Transactional
    public TontinePackDtos.SubstitutionView requestSubstitution(
            Long deliveryId, TontinePackDtos.SubstitutionRequestDto request, Long callerAgencyId) {
        if (request == null || request.originalArticleId() == null || request.replacementArticleId() == null) {
            throw new CustomValidationException("Les articles d'origine et de remplacement sont obligatoires.");
        }
        if (request.originalArticleId().equals(request.replacementArticleId())) {
            throw new CustomValidationException("L'article de remplacement doit être différent de l'article d'origine.");
        }
        if (!StringUtils.hasText(request.reason())) {
            throw new CustomValidationException("Un motif est obligatoire pour demander une substitution.");
        }
        TontineDelivery delivery = deliveryRepository.findById(deliveryId)
                .orElseThrow(() -> new ResourceNotFoundException("Livraison introuvable : " + deliveryId));
        assertDeliveryMutableForSubstitution(delivery, callerAgencyId);
        findItemByArticleId(delivery, request.originalArticleId());

        int qty = request.quantity() != null && request.quantity() > 0 ? request.quantity() : 1;
        Articles replacement = articlesRepository.findById(request.replacementArticleId())
                .orElseThrow(() -> new ResourceNotFoundException("Article de remplacement introuvable : " + request.replacementArticleId()));
        assertReplacementStockAvailable(replacement, qty);

        TontinePackSubstitutionRequest sub = new TontinePackSubstitutionRequest();
        sub.setDeliveryId(deliveryId);
        sub.setOriginalArticleId(request.originalArticleId());
        sub.setReplacementArticleId(request.replacementArticleId());
        sub.setQuantity(qty);
        sub.setReason(request.reason().trim());
        sub.setStatus(TontinePackSubstitutionStatus.PENDING);
        sub.setRequestedBy(currentActor());
        sub.setCreatedAt(LocalDateTime.now(clock));
        var saved = substitutionRepository.save(sub);
        if (notifier != null) {
            notifier.substitutionRequested(saved.getId());
        }
        return toSubView(saved);
    }

    /**
     * Décision gestionnaire sur une substitution : revérifie le statut de la livraison, la présence de la ligne
     * et le stock du remplaçant, puis met à jour l'article, `unitPrice`, `totalPrice` et `saleLine` tout en
     * préservant strictement {@code allocatedLineAmount} (RG-42).
     */
    @Transactional
    public TontinePackDtos.SubstitutionView decideSubstitution(Long substitutionId, boolean approve, Long callerAgencyId) {
        TontinePackSubstitutionRequest sub = substitutionRepository.findById(substitutionId)
                .orElseThrow(() -> new ResourceNotFoundException("Demande de substitution introuvable : " + substitutionId));
        if (sub.getStatus() != TontinePackSubstitutionStatus.PENDING) {
            throw new CustomValidationException("Cette demande de substitution a déjà été décidée.");
        }
        TontineDelivery delivery = deliveryRepository.findById(sub.getDeliveryId())
                .orElseThrow(() -> new ResourceNotFoundException("Livraison introuvable : " + sub.getDeliveryId()));
        if (delivery.getTontineMember() != null) {
            assertMemberAgency(delivery.getTontineMember(), callerAgencyId);
        }

        LocalDateTime now = LocalDateTime.now(clock);
        sub.setDecidedBy(currentActor());
        sub.setDecidedAt(now);
        if (approve) {
            assertDeliveryMutableForSubstitution(delivery, callerAgencyId);
            TontineDeliveryItem item = findItemByArticleId(delivery, sub.getOriginalArticleId());
            Articles replacement = articlesRepository.findById(sub.getReplacementArticleId())
                    .orElseThrow(() -> new ResourceNotFoundException("Article introuvable : " + sub.getReplacementArticleId()));
            assertReplacementStockAvailable(replacement, sub.getQuantity());

            item.setSubstitutedFromArticleId(sub.getOriginalArticleId());
            item.setArticles(replacement);
            item.setArticleName(replacement.getName());

            // RG-42 : allocatedLineAmount est strictement conservé ; totalPrice/unitPrice/saleLine sont alignés dessus.
            BigDecimal allocated = item.getAllocatedLineAmount() != null
                    ? item.getAllocatedLineAmount()
                    : (item.getTotalPrice() != null ? item.getTotalPrice() : TontineMoney.ZERO);
            int qty = item.getQuantity() != null && item.getQuantity() > 0 ? item.getQuantity() : 1;
            BigDecimal unitPrice = allocated.divide(BigDecimal.valueOf(qty), 2, RoundingMode.HALF_UP);
            item.setAllocatedLineAmount(allocated);
            item.setTotalPrice(allocated);
            item.setUnitPrice(unitPrice);
            if (item.getSaleLine() != null) {
                item.getSaleLine().setLineAmount(allocated.doubleValue());
            }

            deliveryRepository.save(delivery);
            sub.setStatus(TontinePackSubstitutionStatus.APPROVED);
        } else {
            sub.setStatus(TontinePackSubstitutionStatus.REJECTED);
        }
        return toSubView(substitutionRepository.save(sub));
    }

    /** Substitutions en attente, limitées à l'agence de l'appelant lorsqu'il en a une. */
    public List<TontinePackDtos.SubstitutionView> listPendingSubstitutions(Long callerAgencyId) {
        return substitutionRepository.findByStatusOrderByCreatedAtDesc(TontinePackSubstitutionStatus.PENDING).stream()
                .filter(s -> callerAgencyId == null || deliveryInAgency(s.getDeliveryId(), callerAgencyId))
                .map(this::toSubView)
                .toList();
    }

    private boolean deliveryInAgency(Long deliveryId, Long agencyId) {
        return deliveryRepository.findById(deliveryId)
                .map(d -> d.getTontineMember() == null || d.getTontineMember().getClient() == null
                        || d.getTontineMember().getClient().getAgencyId() == null
                        || agencyId.equals(d.getTontineMember().getClient().getAgencyId()))
                .orElse(false);
    }

    private static boolean isAlreadyDeliveredOrSettled(TontineMember member) {
        TontineMemberDeliveryStatus st = member.getDeliveryStatus();
        return member.getDelivery() != null
                || st == TontineMemberDeliveryStatus.DELIVERED
                || st == TontineMemberDeliveryStatus.SETTLED_NO_DELIVERY;
    }

    private static void assertDeliveryMutableForSubstitution(TontineDelivery delivery, Long callerAgencyId) {
        TontineMember member = delivery.getTontineMember();
        if (member != null) {
            assertMemberAgency(member, callerAgencyId);
            TontineMemberDeliveryStatus st = member.getDeliveryStatus();
            if (st == TontineMemberDeliveryStatus.DELIVERED
                    || st == TontineMemberDeliveryStatus.SETTLED_NO_DELIVERY) {
                throw new CustomValidationException(
                        "Substitution impossible : la livraison est déjà remise ou soldée.");
            }
        }
    }

    private static TontineDeliveryItem findItemByArticleId(TontineDelivery delivery, Long articleId) {
        for (TontineDeliveryItem item : delivery.getItems()) {
            Long currentId = item.getArticles() != null ? item.getArticles().getId() : item.getArticleId();
            if (articleId.equals(currentId)) {
                return item;
            }
        }
        throw new CustomValidationException(
                "L'article d'origine (#" + articleId + ") ne figure pas dans cette livraison.");
    }

    private void assertReplacementStockAvailable(Articles replacement, int requiredQty) {
        if (warehouseStockPort == null || replacement == null || replacement.getId() == null) {
            return;
        }
        Long agencyId = com.optimize.common.securities.security.agency.AgencyContext.getCurrentAgencyId();
        int available = resolveWarehouseAvailable(agencyId, replacement.getId());
        if (available < requiredQty) {
            throw new CustomValidationException(
                    "Stock insuffisant pour l'article de remplacement « " + replacement.getName()
                            + " » (disponible : " + Math.max(0, available) + ", requis : " + requiredQty + ").");
        }
    }

    private int resolveWarehouseAvailable(Long agencyId, Long articleId) {
        if (warehouseStockPort == null || articleId == null) {
            return 0;
        }
        if (agencyId != null) {
            return Math.max(0, warehouseStockPort.getAvailableQuantity(agencyId, articleId));
        }
        return Math.max(0, warehouseStockPort.getTotalAvailableAcrossAgencies(articleId));
    }

    private static void assertMemberAgency(TontineMember member, Long callerAgencyId) {
        if (callerAgencyId == null) {
            return;
        }
        Long memberAgency = member.getClient() != null ? member.getClient().getAgencyId() : null;
        if (memberAgency != null && !callerAgencyId.equals(memberAgency)) {
            throw new CustomValidationException("Accès refusé : ce membre appartient à une autre agence.");
        }
    }

    private TontinePackDtos.MemberProgressRow buildProgressRow(
            TontineMember member, TontinePack pack, String commercial) {
        BigDecimal available = member.getAvailableContribution() != null ? member.getAvailableContribution() : TontineMoney.ZERO;
        BigDecimal projected = projectedBalanceCalculator.projectExact(member).max(TontineMoney.ZERO)
                .setScale(2, RoundingMode.HALF_UP);
        BigDecimal packPrice = pack.getPackPrice();
        TontinePackProgressStatus status = evaluateProgressStatus(available, projected, packPrice);
        BigDecimal shortfall = packPrice.compareTo(projected) > 0
                ? packPrice.subtract(projected).setScale(2, RoundingMode.HALF_UP)
                : TontineMoney.ZERO;
        int pct = TontineMoney.isPositive(packPrice)
                ? Math.min(100, available.multiply(BigDecimal.valueOf(100))
                .divide(packPrice, 0, RoundingMode.HALF_UP).intValue())
                : 0;
        return new TontinePackDtos.MemberProgressRow(
                member.getId(),
                member.getClient() != null ? member.getClient().getId() : null,
                member.getClient() != null ? member.getClient().getFullName() : "—",
                member.getClient() != null ? member.getClient().getPhone() : null,
                commercial,
                pack.getId(),
                pack.getCode(),
                pack.getName(),
                packPrice,
                available,
                projected,
                shortfall,
                pct,
                status);
    }

    private TontinePackProgressStatus evaluateProgressStatus(TontineMember member, TontinePack pack) {
        BigDecimal available = member.getAvailableContribution() != null ? member.getAvailableContribution() : TontineMoney.ZERO;
        BigDecimal projected = projectedBalanceCalculator.projectExact(member).max(TontineMoney.ZERO);
        return evaluateProgressStatus(available, projected, pack.getPackPrice());
    }

    private static TontinePackProgressStatus evaluateProgressStatus(
            BigDecimal available, BigDecimal projected, BigDecimal packPrice) {
        if (available.compareTo(packPrice) >= 0) {
            return TontinePackProgressStatus.PACK_REACHED;
        }
        if (projected.compareTo(packPrice) >= 0) {
            return TontinePackProgressStatus.ON_TRACK;
        }
        return TontinePackProgressStatus.BEHIND;
    }

    private static int statusPriority(TontinePackProgressStatus s) {
        return switch (s) {
            case BEHIND -> 0;
            case ON_TRACK -> 1;
            case PACK_REACHED -> 2;
        };
    }

    private Long resolveSessionId(Long sessionId) {
        if (sessionId != null) {
            return sessionId;
        }
        return sessionRepository.findFirstByStatusOrderByYearDesc(TontineSessionStatus.ACTIVE)
                .map(TontineSession::getId)
                .orElse(null);
    }

    private TontinePackDtos.SubstitutionView toSubView(TontinePackSubstitutionRequest s) {
        return new TontinePackDtos.SubstitutionView(
                s.getId(), s.getDeliveryId(), s.getOriginalArticleId(), s.getReplacementArticleId(),
                s.getQuantity(), s.getReason(), s.getStatus(), s.getRequestedBy(),
                s.getDecidedBy(), s.getDecidedAt(), s.getCreatedAt(),
                deliveryRepository.findById(s.getDeliveryId())
                        .map(delivery -> delivery.getTontineMember() == null
                                || delivery.getTontineMember().getClient() == null
                                ? null : delivery.getTontineMember().getClient().getFullName())
                        .orElse(null),
                articleName(s.getOriginalArticleId()),
                articleName(s.getReplacementArticleId()));
    }

    private String articleName(Long articleId) {
        return articleId == null ? null
                : articlesRepository.findById(articleId).map(Articles::getCommercialName).orElse(null);
    }

    private static String currentActor() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        return auth != null && StringUtils.hasText(auth.getName()) ? auth.getName() : "System";
    }
}
