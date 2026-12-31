package com.optimize.elykia.tontine.application;

import com.optimize.common.securities.security.agency.AgencyContext;
import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.common.entities.exception.ResourceNotFoundException;
import com.optimize.elykia.inventory.application.CatalogPackService;
import com.optimize.elykia.inventory.domain.Articles;
import com.optimize.elykia.inventory.domain.CatalogPack;
import com.optimize.elykia.inventory.domain.CatalogPackStatus;
import com.optimize.elykia.inventory.infrastructure.persistence.ArticlesRepository;
import com.optimize.elykia.inventory.web.dto.CatalogPackDtos;
import com.optimize.elykia.shared.web.PageResponse;
import com.optimize.elykia.shared.web.SortWhitelist;
import com.optimize.elykia.tontine.domain.*;
import com.optimize.elykia.tontine.infrastructure.persistence.TontinePackHistoryRepository;
import com.optimize.elykia.tontine.infrastructure.persistence.TontinePackRepository;
import com.optimize.elykia.tontine.infrastructure.persistence.TontineSessionRepository;
import com.optimize.elykia.tontine.web.dto.TontinePackDtos;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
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

/**
 * Gestion du catalogue des Packs Tontine (Lot 3.1 : RG-01 à RG-08, RG-36 à RG-38, CH-09, CH-10 A, CH-15).
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class TontinePackCatalogService {

    private static final SortWhitelist SORT = SortWhitelist.of(
            "id", "code", "name", "packPrice", "retailValue", "enrolledCount", "status", "publishedAt");

    private final TontinePackRepository packRepository;
    private final TontinePackHistoryRepository historyRepository;
    private final TontineSessionRepository sessionRepository;
    private final ArticlesRepository articlesRepository;
    private final TontinePriceGridService priceGridService;
    private final TontineSettings settings;
    private final Clock clock;
    private final CatalogPackService catalogPackService;

    private com.optimize.elykia.tontine.infrastructure.persistence.TontineMemberPackHistoryRepository memberPackHistoryRepository;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    public void setMemberPackHistoryRepository(
            com.optimize.elykia.tontine.infrastructure.persistence.TontineMemberPackHistoryRepository memberPackHistoryRepository) {
        this.memberPackHistoryRepository = memberPackHistoryRepository;
    }

    public PageResponse<TontinePackDtos.PackView> listPacks(
            Long sessionId, TontinePackStatus status, Pageable pageable, boolean includeFinancials) {
        Pageable safe = SORT.apply(pageable);
        Page<TontinePack> page = packRepository.search(sessionId, status, safe);
        return PageResponse.of(page.map(p -> toView(p, includeFinancials)));
    }

    /** Catalogue publié filtré pour une agence donnée — ne renvoie jamais coût ni marge (RG-48). */
    public List<TontinePackDtos.PackView> listPublishedForAgency(Long sessionId, Long agencyId) {
        Long resolvedSession = sessionId;
        if (resolvedSession == null) {
            resolvedSession = sessionRepository.findFirstByStatusOrderByYearDesc(TontineSessionStatus.ACTIVE)
                    .map(TontineSession::getId)
                    .orElse(null);
        }
        if (resolvedSession == null) {
            return List.of();
        }
        return packRepository.findByTontineSessionIdAndStatusOrderByPackPriceAsc(
                        resolvedSession, TontinePackStatus.PUBLISHED)
                .stream()
                .filter(p -> p.isAvailableForAgency(agencyId))
                .filter(p -> !p.isQuotaReached())
                .filter(p -> p.isOpenOn(LocalDate.now(clock)))
                .map(p -> toView(p, false))
                .toList();
    }

    /**
     * Vitrine publique : packs publiés de la session active, sans filtre d'agence,
     * sans coût, marge, quota ni prix.
     */
    public List<TontinePackDtos.ShowcasePackView> listPublishedShowcase() {
        Long sessionId = sessionRepository.findFirstByStatusOrderByYearDesc(TontineSessionStatus.ACTIVE)
                .map(TontineSession::getId)
                .orElse(null);
        if (sessionId == null) {
            return List.of();
        }
        return packRepository.findByTontineSessionIdAndStatusOrderByPackPriceAsc(
                        sessionId, TontinePackStatus.PUBLISHED)
                .stream()
                .filter(p -> p.isOpenOn(LocalDate.now(clock)))
                .map(p -> new TontinePackDtos.ShowcasePackView(
                        p.getId(),
                        p.getName(),
                        p.getDescription(),
                        p.getImageObjectKey()))
                .toList();
    }

    public TontinePackDtos.PackView getPack(Long packId, boolean includeFinancials) {
        TontinePack pack = requirePack(packId);
        return toView(pack, includeFinancials);
    }

    public List<TontinePackDtos.PackHistoryView> getHistory(Long packId) {
        return historyRepository.findByPackIdOrderByOccurredAtDesc(packId).stream()
                .map(h -> new TontinePackDtos.PackHistoryView(
                        h.getId(), h.getPackId(), h.getAction(), h.getActor(), h.getOccurredAt(), h.getReason()))
                .toList();
    }

    /** @deprecated composition libre ; utiliser {@link TontinePackOfferService#createOffer}. */
    @Deprecated(forRemoval = true)
    @Transactional
    public TontinePackDtos.PackView createPack(TontinePackDtos.SavePackRequest request) {
        validateBasicRequest(request);
        if (!sessionRepository.existsById(request.tontineSessionId())) {
            throw new ResourceNotFoundException("Session tontine introuvable : " + request.tontineSessionId());
        }
        String code = request.code().trim().toUpperCase();
        if (packRepository.existsByTontineSessionIdAndCodeIgnoreCaseAndStatusNot(request.tontineSessionId(), code, TontinePackStatus.ARCHIVED)) {
            throw new CustomValidationException("Un pack avec le code « " + code + " » existe déjà pour cette édition.");
        }
        LocalDateTime now = LocalDateTime.now(clock);
        String actor = currentActor();

        TontinePack pack = new TontinePack();
        pack.setTontineSessionId(request.tontineSessionId());
        pack.setCode(code);
        pack.setStatus(TontinePackStatus.DRAFT);
        pack.setCreatedAt(now);
        pack.setCreatedBy(actor);
        pack.setUpdatedAt(now);
        pack.setUpdatedBy(actor);

        applyCompositionAndPricing(pack, request);
        linkCatalogOffer(pack, false);
        TontinePack saved = packRepository.save(pack);
        recordHistory(saved.getId(), "CREATED", null, summaryJson(saved), actor, now, "Création du pack");
        return toView(saved, true);
    }

    /** @deprecated composition libre ; utiliser {@link TontinePackOfferService#updateOffer}. */
    @Deprecated(forRemoval = true)
    @Transactional
    public TontinePackDtos.PackView updatePack(Long packId, TontinePackDtos.SavePackRequest request) {
        TontinePack pack = requirePack(packId);
        if (pack.getStatus() != TontinePackStatus.DRAFT) {
            throw new CustomValidationException(
                    "Un pack publié ou fermé est figé (RG-06). Dupliquez-le pour créer une variante.");
        }
        validateBasicRequest(request);
        String newCode = request.code().trim().toUpperCase();
        if (!newCode.equalsIgnoreCase(pack.getCode())
                && packRepository.existsByTontineSessionIdAndCodeIgnoreCaseAndStatusNot(pack.getTontineSessionId(), newCode, TontinePackStatus.ARCHIVED)) {
            throw new CustomValidationException("Un pack avec le code « " + newCode + " » existe déjà pour cette édition.");
        }
        String oldSummary = summaryJson(pack);
        LocalDateTime now = LocalDateTime.now(clock);
        String actor = currentActor();

        pack.setCode(newCode);
        pack.setUpdatedAt(now);
        pack.setUpdatedBy(actor);
        applyCompositionAndPricing(pack, request);
        linkCatalogOffer(pack, false);

        TontinePack saved = packRepository.save(pack);
        recordHistory(saved.getId(), "UPDATED", oldSummary, summaryJson(saved), actor, now, "Mise à jour du brouillon");
        return toView(saved, true);
    }

    private TontineNotifier notifier;

    @org.springframework.beans.factory.annotation.Autowired
    public void setNotifier(TontineNotifier notifier) {
        this.notifier = notifier;
    }

    @Transactional
    public TontinePackDtos.PackView publishPack(Long packId) {
        TontinePack pack = requirePack(packId);
        if (pack.getStatus() != TontinePackStatus.DRAFT) {
            throw new CustomValidationException("Seul un pack en brouillon peut être publié.");
        }
        if (pack.getItems().size() < 2) {
            throw new CustomValidationException("Un pack doit contenir au moins 2 articles distincts (RG-01).");
        }
        if (pack.getCatalogPackVersionId() != null
                && catalogPackService.hasDisabledArticle(pack.getCatalogPackVersionId())) {
            throw new CustomValidationException(
                    "Publication bloquée : un article de la version catalogue liée est désactivé.");
        }
        assertStakeCoversPrice(pack);
        if (pack.getEnrollmentEndDate() != null && pack.getEnrollmentEndDate().isBefore(LocalDate.now(clock))) {
            throw new CustomValidationException("La date de fin d'adhésion de l'offre est déjà passée.");
        }
        assertVariantPricesStillEqual(pack);
        activateLinkedCatalogPack(pack);
        // Recalcul des coûts et prix actuels avant publication afin de contrôler une marge à jour (CH-15).
        refreshCurrentCostsBeforePublish(pack);
        int minMarginPct = settings.packMinMarginPercent();
        if (settings.isPackMarginBlocking() && TontineMoney.isPositive(pack.getPackPrice())) {
            BigDecimal marginPct = pack.getEstimatedMargin()
                    .multiply(BigDecimal.valueOf(100))
                    .divide(pack.getPackPrice(), 2, RoundingMode.HALF_UP);
            if (marginPct.compareTo(BigDecimal.valueOf(minMarginPct)) < 0) {
                throw new CustomValidationException(
                        "Publication bloquée (CH-15) : marge prévue " + marginPct + " % inférieure au seuil minimal "
                                + minMarginPct + " %.");
            }
        }
        LocalDateTime now = LocalDateTime.now(clock);
        String actor = currentActor();
        pack.setStatus(TontinePackStatus.PUBLISHED);
        pack.setPublishedAt(now);
        pack.setPublishedBy(actor);
        pack.setUpdatedAt(now);
        pack.setUpdatedBy(actor);
        TontinePack saved = packRepository.save(pack);
        if (notifier != null) {
            notifier.offerPublished(saved);
        }
        recordHistory(saved.getId(), "PUBLISHED", null, summaryJson(saved), actor, now, "Publication du pack");
        return toView(saved, true);
    }

    private void assertStakeCoversPrice(TontinePack pack) {
        BigDecimal proposed = TontinePackAllocator.computeAssociatedDailyStake(
                pack.getPackPrice(), settings.packMinDailyStake());
        if (pack.getAssociatedDailyStake() == null || pack.getAssociatedDailyStake().compareTo(proposed) < 0
                || !TontinePackAllocator.isStakeStep(pack.getAssociatedDailyStake())) {
            throw new CustomValidationException(
                    "La mise de l'offre doit être un multiple de 100 au moins égal à " + proposed.intValue()
                            + " FCFA par jour. Modifiez le brouillon avant de le publier.");
        }
    }

    /**
     * La composition publiée reste celle de la version liée. Un pack de catalogue encore en brouillon
     * (saisie antérieure au catalogue) est activé sans être réécrit.
     */
    private void activateLinkedCatalogPack(TontinePack pack) {
        if (pack.getCatalogPackId() == null) {
            return;
        }
        CatalogPack catalog = catalogPackService.requirePack(pack.getCatalogPackId());
        if (catalog.getStatus() == CatalogPackStatus.ARCHIVED) {
            throw new CustomValidationException("Publication bloquée : le pack du catalogue est archivé.");
        }
        if (catalog.getStatus() == CatalogPackStatus.DRAFT) {
            if (!catalog.getCurrentVersionId().equals(pack.getCatalogPackVersionId())) {
                throw new CustomValidationException(
                        "Publication bloquée : activez d'abord le pack dans Stock > Packs.");
            }
            catalogPackService.activate(catalog.getId());
        }
    }

    private void refreshCurrentCostsBeforePublish(TontinePack pack) {
        List<Long> ids = pack.getItems().stream().map(TontinePackItem::getArticleId).toList();
        Map<Long, Articles> byId = new HashMap<>();
        articlesRepository.findAllById(ids).forEach(a -> byId.put(a.getId(), a));
        BigDecimal totalCost = TontineMoney.ZERO;
        for (TontinePackItem item : pack.getItems()) {
            Articles article = byId.get(item.getArticleId());
            if (article != null) {
                BigDecimal unitCost = BigDecimal.valueOf(Math.max(0d, article.getPurchasePrice()))
                        .setScale(2, RoundingMode.HALF_UP);
                item.setEstimatedUnitCost(unitCost);
            }
            totalCost = totalCost.add(item.getEstimatedUnitCost().multiply(BigDecimal.valueOf(item.getQuantity())));
        }
        pack.setEstimatedCost(totalCost.setScale(2, RoundingMode.HALF_UP));
        pack.setEstimatedMargin(pack.getPackPrice().subtract(totalCost).setScale(2, RoundingMode.HALF_UP));
    }

    @Transactional
    public TontinePackDtos.PackView closePack(Long packId, String reason) {
        TontinePack pack = requirePack(packId);
        if (pack.getStatus() != TontinePackStatus.PUBLISHED) {
            throw new CustomValidationException("Seul un pack publié peut être fermé aux adhésions.");
        }
        if (!StringUtils.hasText(reason)) {
            throw new CustomValidationException("Un motif est obligatoire pour fermer un pack aux adhésions.");
        }
        LocalDateTime now = LocalDateTime.now(clock);
        String actor = currentActor();
        pack.setStatus(TontinePackStatus.CLOSED_TO_ENROLLMENT);
        pack.setCloseReason(reason.trim());
        pack.setUpdatedAt(now);
        pack.setUpdatedBy(actor);
        TontinePack saved = packRepository.save(pack);
        recordHistory(saved.getId(), "CLOSED", null, summaryJson(saved), actor, now, reason.trim());
        return toView(saved, true);
    }

    @Transactional
    public void deleteOrArchivePack(Long packId) {
        TontinePack pack = requirePack(packId);
        if (pack.getEnrolledCount() > 0) {
            throw new CustomValidationException(
                    "Suppression impossible (RG-08) : " + pack.getEnrolledCount() + " membre(s) inscrit(s) sur ce pack.");
        }
        if (memberPackHistoryRepository != null
                && memberPackHistoryRepository.existsByNewPackIdAndStatus(packId, TontinePackChangeStatus.PENDING_APPROVAL)) {
            throw new CustomValidationException(
                    "Archivage impossible : des demandes de changement de pack en attente visent ce pack.");
        }
        LocalDateTime now = LocalDateTime.now(clock);
        String actor = currentActor();
        pack.setStatus(TontinePackStatus.ARCHIVED);
        pack.setUpdatedAt(now);
        pack.setUpdatedBy(actor);
        packRepository.save(pack);
        recordHistory(pack.getId(), "ARCHIVED", null, summaryJson(pack), actor, now, "Archivage pack sans inscrit");
    }

    /** @deprecated recopie une composition ; utiliser {@link TontinePackOfferService#carryOver}. */
    @Deprecated(forRemoval = true)
    @Transactional
    public TontinePackDtos.PackView duplicatePack(Long packId, TontinePackDtos.DuplicatePackRequest request) {
        TontinePack source = requirePack(packId);
        Long targetSessionId = request != null && request.targetSessionId() != null
                ? request.targetSessionId()
                : source.getTontineSessionId();
        if (!sessionRepository.existsById(targetSessionId)) {
            throw new ResourceNotFoundException("Session cible introuvable : " + targetSessionId);
        }
        String newCode = request != null && StringUtils.hasText(request.newCode())
                ? request.newCode().trim().toUpperCase()
                : source.getCode() + "_COPY";
        if (packRepository.existsByTontineSessionIdAndCodeIgnoreCaseAndStatusNot(targetSessionId, newCode, TontinePackStatus.ARCHIVED)) {
            throw new CustomValidationException("Le code « " + newCode + " » existe déjà sur la session cible.");
        }
        if (source.getCatalogPackId() != null
                && packRepository.existsByTontineSessionIdAndCatalogPackIdAndStatusNot(targetSessionId, source.getCatalogPackId(), TontinePackStatus.ARCHIVED)
                && targetSessionId.equals(source.getTontineSessionId())) {
            // Même édition : la copie reçoit un nouveau code, donc un pack catalogue distinct.
        } else if (source.getCatalogPackId() != null
                && packRepository.existsByTontineSessionIdAndCatalogPackIdAndStatusNot(targetSessionId, source.getCatalogPackId(), TontinePackStatus.ARCHIVED)) {
            throw new CustomValidationException(
                    "Cette édition propose déjà une offre liée à ce pack du catalogue.");
        }
        LocalDateTime now = LocalDateTime.now(clock);
        String actor = currentActor();

        TontinePack copy = new TontinePack();
        copy.setTontineSessionId(targetSessionId);
        copy.setCode(newCode);
        copy.setName(request != null && StringUtils.hasText(request.newName())
                ? request.newName().trim()
                : source.getName() + " (copie)");
        copy.setDescription(source.getDescription());
        copy.setImageObjectKey(source.getImageObjectKey());
        copy.setScopeAllAgencies(source.isScopeAllAgencies());
        copy.setAgencyIds(new HashSet<>(source.getAgencyIds()));
        copy.setRetailValue(source.getRetailValue());
        copy.setPackPrice(source.getPackPrice());
        copy.setDiscountAmount(source.getDiscountAmount());
        copy.setDiscountPercent(source.getDiscountPercent());
        copy.setAssociatedDailyStake(source.getAssociatedDailyStake());
        copy.setEstimatedCost(source.getEstimatedCost());
        copy.setEstimatedMargin(source.getEstimatedMargin());
        copy.setQuota(source.getQuota());
        copy.setEnrolledCount(0);
        copy.setStatus(TontinePackStatus.DRAFT);
        copy.setCreatedAt(now);
        copy.setCreatedBy(actor);
        copy.setUpdatedAt(now);
        copy.setUpdatedBy(actor);

        for (TontinePackItem item : source.getItems()) {
            TontinePackItem cloned = new TontinePackItem();
            cloned.setPack(copy);
            cloned.setArticleId(item.getArticleId());
            cloned.setArticleName(item.getArticleName());
            cloned.setSalePackMode(item.getSalePackMode());
            cloned.setPackLabel(item.getPackLabel());
            cloned.setUnitsPerPack(item.getUnitsPerPack());
            cloned.setQuantity(item.getQuantity());
            cloned.setTontineUnitPrice(item.getTontineUnitPrice());
            cloned.setRetailLineAmount(item.getRetailLineAmount());
            cloned.setAllocatedLineAmount(item.getAllocatedLineAmount());
            cloned.setEstimatedUnitCost(item.getEstimatedUnitCost());
            cloned.setSlotLabel(item.getSlotLabel());
            cloned.setDefaultArticleId(item.getDefaultArticleId());
            for (TontinePackItemVariant variant : item.getVariants()) {
                TontinePackItemVariant clonedVariant = new TontinePackItemVariant();
                clonedVariant.setItem(cloned);
                clonedVariant.setArticleId(variant.getArticleId());
                clonedVariant.setArticleName(variant.getArticleName());
                clonedVariant.setSortOrder(variant.getSortOrder());
                clonedVariant.setTontineUnitPrice(variant.getTontineUnitPrice());
                cloned.getVariants().add(clonedVariant);
            }
            copy.getItems().add(cloned);
        }

        if (source.getCatalogPackId() != null
                && !targetSessionId.equals(source.getTontineSessionId())
                && !packRepository.existsByTontineSessionIdAndCatalogPackIdAndStatusNot(targetSessionId, source.getCatalogPackId(), TontinePackStatus.ARCHIVED)) {
            copy.setCatalogPackId(source.getCatalogPackId());
            copy.setCatalogPackVersionId(source.getCatalogPackVersionId());
        } else {
            linkCatalogOffer(copy, false);
        }

        TontinePack saved = packRepository.save(copy);
        recordHistory(saved.getId(), "DUPLICATED", null, summaryJson(saved), actor, now,
                "Dupliqué depuis le pack #" + source.getId());
        return toView(saved, true);
    }

    void applyCompositionAndPricing(TontinePack pack, TontinePackDtos.SavePackRequest request) {
        pack.setName(request.name().trim());
        pack.setDescription(StringUtils.hasText(request.description()) ? request.description().trim() : null);
        pack.setImageObjectKey(StringUtils.hasText(request.imageObjectKey()) ? request.imageObjectKey().trim() : null);
        boolean allAgencies = request.scopeAllAgencies() == null || Boolean.TRUE.equals(request.scopeAllAgencies());
        pack.setScopeAllAgencies(allAgencies);
        pack.setAgencyIds(allAgencies || request.agencyIds() == null
                ? new HashSet<>()
                : new HashSet<>(request.agencyIds()));
        if (!allAgencies && pack.getAgencyIds().isEmpty()) {
            throw new CustomValidationException("Sélectionnez au moins une agence ou cochez « Toutes les agences ».");
        }
        pack.setQuota(request.quota() != null && request.quota() > 0 ? request.quota() : null);

        Long pricingAgency = !allAgencies && pack.getAgencyIds().size() == 1
                ? pack.getAgencyIds().iterator().next()
                : null;

        Set<Long> seenArticles = new HashSet<>();
        List<TontinePackItem> builtItems = new ArrayList<>();
        List<BigDecimal> retailAmounts = new ArrayList<>();
        BigDecimal totalRetail = TontineMoney.ZERO;
        BigDecimal totalCost = TontineMoney.ZERO;

        for (TontinePackDtos.PackItemRequest itemReq : request.items()) {
            if (itemReq.articleId() == null || !seenArticles.add(itemReq.articleId())) {
                throw new CustomValidationException(
                        "Chaque article d'un pack doit être distinct (RG-01).");
            }
            int qty = itemReq.quantity() != null ? itemReq.quantity() : 0;
            if (qty <= 0) {
                throw new CustomValidationException("La quantité d'un article de pack doit être strictement positive.");
            }
            Articles article = articlesRepository.findById(itemReq.articleId())
                    .orElseThrow(() -> new ResourceNotFoundException("Article introuvable : " + itemReq.articleId()));
            String slotLabel = StringUtils.hasText(itemReq.slotLabel()) ? itemReq.slotLabel().trim() : article.getName();

            BigDecimal unitPrice = resolveTontineUnitPrice(article, pricingAgency);
            BigDecimal retailLine = unitPrice.multiply(BigDecimal.valueOf(qty)).setScale(2, RoundingMode.HALF_UP);
            BigDecimal unitCost = BigDecimal.valueOf(Math.max(0d, article.getPurchasePrice()))
                    .setScale(2, RoundingMode.HALF_UP);

            TontinePackItem item = new TontinePackItem();
            item.setPack(pack);
            item.setArticleId(article.getId());
            item.setArticleName(article.getName());
            item.setSalePackMode(StringUtils.hasText(itemReq.salePackMode()) ? itemReq.salePackMode().trim() : "UNIT");
            item.setPackLabel(StringUtils.hasText(itemReq.packLabel()) ? itemReq.packLabel().trim() : null);
            item.setUnitsPerPack(itemReq.unitsPerPack() != null && itemReq.unitsPerPack() > 0 ? itemReq.unitsPerPack() : 1);
            item.setQuantity(qty);
            item.setTontineUnitPrice(unitPrice);
            item.setRetailLineAmount(retailLine);
            item.setEstimatedUnitCost(unitCost);
            item.setSlotLabel(slotLabel);
            item.setDefaultArticleId(article.getId());
            item.getVariants().add(variant(item, article, 0, unitPrice));
            int order = 1;
            for (Long variantId : itemReq.variantArticleIds() == null ? List.<Long>of() : itemReq.variantArticleIds()) {
                if (variantId == null || variantId.equals(article.getId())) {
                    continue;
                }
                if (!seenArticles.add(variantId)) {
                    throw new CustomValidationException(
                            "Chaque article d'un pack doit être distinct (RG-01) : un article est proposé deux fois.");
                }
                Articles other = articlesRepository.findById(variantId)
                        .orElseThrow(() -> new ResourceNotFoundException("Article introuvable : " + variantId));
                Long comparisonAgency = comparisonAgency(pricingAgency);
                assertSamePrice(slotLabel,
                        article.getName(), resolveTontineUnitPrice(article, comparisonAgency),
                        other.getName(), resolveTontineUnitPrice(other, comparisonAgency));
                item.getVariants().add(variant(item, other, order++, unitPrice));
            }

            builtItems.add(item);
            retailAmounts.add(retailLine);
            totalRetail = totalRetail.add(retailLine);
            totalCost = totalCost.add(unitCost.multiply(BigDecimal.valueOf(qty)));
        }

        BigDecimal packPrice = request.packPrice().setScale(0, RoundingMode.HALF_UP).setScale(2, RoundingMode.UNNECESSARY);
        if (packPrice.compareTo(BigDecimal.ZERO) <= 0 || packPrice.compareTo(totalRetail) > 0) {
            throw new CustomValidationException(
                    "Le prix du pack (" + packPrice + ") doit être strictement positif et inférieur ou égal à la valeur au détail ("
                            + totalRetail + ") — RG-03.");
        }

        List<BigDecimal> allocated = TontinePackAllocator.allocateProrata(retailAmounts, packPrice);
        for (int i = 0; i < builtItems.size(); i++) {
            builtItems.get(i).setAllocatedLineAmount(allocated.get(i));
        }

        pack.getItems().clear();
        pack.getItems().addAll(builtItems);

        BigDecimal discount = totalRetail.subtract(packPrice).setScale(2, RoundingMode.HALF_UP);
        BigDecimal discountPct = totalRetail.compareTo(BigDecimal.ZERO) > 0
                ? discount.multiply(BigDecimal.valueOf(100)).divide(totalRetail, 4, RoundingMode.HALF_UP)
                : BigDecimal.ZERO;

        pack.setRetailValue(totalRetail.setScale(2, RoundingMode.HALF_UP));
        pack.setPackPrice(packPrice);
        pack.setDiscountAmount(discount);
        pack.setDiscountPercent(discountPct);
        pack.setEstimatedCost(totalCost.setScale(2, RoundingMode.HALF_UP));
        pack.setEstimatedMargin(packPrice.subtract(totalCost).setScale(2, RoundingMode.HALF_UP));
        pack.setAssociatedDailyStake(
                TontinePackAllocator.computeAssociatedDailyStake(packPrice, settings.packMinDailyStake()));
    }

    private static TontinePackItemVariant variant(TontinePackItem item, Articles article, int order,
                                                  BigDecimal unitPrice) {
        TontinePackItemVariant variant = new TontinePackItemVariant();
        variant.setItem(item);
        variant.setArticleId(article.getId());
        variant.setArticleName(article.getName());
        variant.setSortOrder(order);
        variant.setTontineUnitPrice(unitPrice);
        return variant;
    }

    private static void assertSamePrice(String slotLabel, String defaultName, BigDecimal defaultPrice,
                                        String variantName, BigDecimal variantPrice) {
        if (defaultPrice.compareTo(variantPrice) != 0) {
            throw new CustomValidationException("Poste « " + slotLabel + " » : « " + variantName + " » est à "
                    + variantPrice.stripTrailingZeros().toPlainString() + " FCFA et « " + defaultName + " » à "
                    + defaultPrice.stripTrailingZeros().toPlainString()
                    + " FCFA. Toutes les variantes d'un poste doivent avoir le même prix tontine.");
        }
    }

    /** Les prix ont pu changer depuis le brouillon : les variantes sont recontrôlées aux prix du jour. */
    private void assertVariantPricesStillEqual(TontinePack pack) {
        Long pricingAgency = !pack.isScopeAllAgencies() && pack.getAgencyIds().size() == 1
                ? pack.getAgencyIds().iterator().next()
                : null;
        for (TontinePackItem item : pack.getItems()) {
            if (!item.isCustomizable()) {
                continue;
            }
            BigDecimal reference = null;
            for (TontinePackItemVariant variant : item.getVariants()) {
                Articles article = articlesRepository.findById(variant.getArticleId())
                        .orElseThrow(() -> new CustomValidationException(
                                "L'article « " + variant.getArticleName() + " » n'existe plus."));
                BigDecimal price = resolveTontineUnitPrice(article, comparisonAgency(pricingAgency));
                if (reference == null) {
                    reference = price;
                } else {
                    assertSamePrice(item.getSlotLabel(), item.getArticleName(), reference,
                            variant.getArticleName(), price);
                }
            }
        }
    }

    /**
     * Grille qui sert à comparer les variantes : celle de l'agence visée par l'offre, sinon celle de l'agence
     * de travail. Les prix tontine se saisissent par agence : sans elle, on comparerait les prix de vente.
     */
    static Long comparisonAgency(Long pricingAgency) {
        return pricingAgency != null ? pricingAgency : AgencyContext.getCurrentAgencyId();
    }

    BigDecimal resolveTontineUnitPrice(Articles article, Long agencyId) {
        return priceGridService.findPrice(article.getId(), agencyId)
                .map(TontineArticlePrice::getUnitPrice)
                .filter(TontineMoney::isPositive)
                .orElseGet(() -> {
                    double fallback = article.getCreditSalePrice() > 0 ? article.getCreditSalePrice() : article.getSellingPrice();
                    return BigDecimal.valueOf(Math.max(0d, fallback)).setScale(2, RoundingMode.HALF_UP);
                });
    }

    private static void validateBasicRequest(TontinePackDtos.SavePackRequest request) {
        if (request == null || request.tontineSessionId() == null) {
            throw new CustomValidationException("La session tontine est obligatoire.");
        }
        if (!StringUtils.hasText(request.code()) || !StringUtils.hasText(request.name())) {
            throw new CustomValidationException("Le code et le nom du pack sont obligatoires.");
        }
        if (request.packPrice() == null || request.packPrice().compareTo(BigDecimal.ZERO) <= 0) {
            throw new CustomValidationException("Le prix du pack doit être strictement positif.");
        }
        if (request.items() == null || request.items().size() < 2) {
            throw new CustomValidationException("Un pack doit comporter au moins 2 articles distincts (RG-01).");
        }
    }

    public TontinePackDtos.PackView toView(TontinePack p, boolean includeFinancials) {
        List<TontinePackDtos.PackItemView> items = p.getItems().stream()
                .map(i -> new TontinePackDtos.PackItemView(
                        i.getId(),
                        i.getArticleId(),
                        i.getArticleName(),
                        i.getSalePackMode(),
                        i.getPackLabel(),
                        i.getUnitsPerPack(),
                        i.getQuantity(),
                        i.getTontineUnitPrice(),
                        i.getRetailLineAmount(),
                        i.getAllocatedLineAmount(),
                        includeFinancials ? i.getEstimatedUnitCost() : null,
                        i.getSlotLabel(),
                        i.getDefaultArticleId(),
                        i.isCustomizable(),
                        i.getVariants().stream()
                                .map(v -> new TontinePackDtos.PackVariantView(
                                        v.getArticleId(), v.getArticleName(), v.getSortOrder()))
                                .toList()))
                .toList();
        return new TontinePackDtos.PackView(
                p.getId(),
                p.getTontineSessionId(),
                p.getCode(),
                p.getName(),
                p.getDescription(),
                p.getImageObjectKey(),
                p.isScopeAllAgencies(),
                p.getAgencyIds() != null ? Set.copyOf(p.getAgencyIds()) : Set.of(),
                p.getRetailValue(),
                p.getPackPrice(),
                p.getDiscountAmount(),
                p.getDiscountPercent(),
                p.getAssociatedDailyStake(),
                includeFinancials ? p.getEstimatedCost() : null,
                includeFinancials ? p.getEstimatedMargin() : null,
                p.getQuota(),
                p.getEnrolledCount(),
                p.getStatus(),
                p.getPublishedAt(),
                p.getPublishedBy(),
                p.getCloseReason(),
                items,
                p.getCatalogPackId(),
                p.getCatalogPackVersionId(),
                p.getEnrollmentStartDate(),
                p.getEnrollmentEndDate(),
                TontinePackAllocator.computeAssociatedDailyStake(p.getPackPrice(), settings.packMinDailyStake()));
    }

    private void linkCatalogOffer(TontinePack pack, boolean activateIfPublished) {
        List<CatalogPackDtos.ItemRequest> items = pack.getItems().stream()
                .map(i -> new CatalogPackDtos.ItemRequest(
                        i.getArticleId(), i.getSalePackMode(), i.getPackLabel(), i.getUnitsPerPack(), i.getQuantity(),
                        i.getSlotLabel().equals(i.getArticleName()) ? null : i.getSlotLabel(),
                        null,
                        i.isCustomizable()
                                ? i.getVariants().stream()
                                .map(v -> new CatalogPackDtos.VariantRequest(v.getArticleId(), v.getSortOrder()))
                                .toList()
                                : null))
                .toList();
        CatalogPack catalog;
        if (pack.getCatalogPackId() != null) {
            catalog = catalogPackService.syncFromTontineOffer(
                    pack.getCatalogPackId(), pack.getCode(), pack.getName(), pack.getDescription(),
                    pack.getImageObjectKey(), items, activateIfPublished);
        } else {
            catalog = catalogPackService.ensureForTontineOffer(
                    pack.getCode(), pack.getName(), pack.getDescription(), pack.getImageObjectKey(),
                    items, activateIfPublished);
        }
        if (pack.getTontineSessionId() != null
                && packRepository.existsByTontineSessionIdAndCatalogPackIdAndStatusNot(pack.getTontineSessionId(), catalog.getId(), TontinePackStatus.ARCHIVED)
                && (pack.getId() == null || !catalog.getId().equals(pack.getCatalogPackId()))) {
            throw new CustomValidationException(
                    "Cette édition propose déjà une offre liée au pack catalogue « " + catalog.getCode() + " ».");
        }
        pack.setCatalogPackId(catalog.getId());
        pack.setCatalogPackVersionId(catalog.getCurrentVersionId());
    }

    TontinePack requirePack(Long packId) {
        return packRepository.findById(packId)
                .orElseThrow(() -> new ResourceNotFoundException("Pack tontine introuvable : " + packId));
    }

    void recordHistory(Long packId, String action, String oldJson, String newJson,
                               String actor, LocalDateTime now, String reason) {
        TontinePackHistory h = new TontinePackHistory();
        h.setPackId(packId);
        h.setAction(action);
        h.setOldJson(oldJson);
        h.setNewJson(newJson);
        h.setActor(actor);
        h.setOccurredAt(now);
        h.setReason(reason);
        historyRepository.save(h);
    }

    static String summaryJson(TontinePack p) {
        String safeCode = p.getCode() == null ? "" : p.getCode().replace("\\", "\\\\").replace("\"", "\\\"");
        return "{\"code\":\"" + safeCode + "\",\"packPrice\":" + p.getPackPrice()
                + ",\"retailValue\":" + p.getRetailValue() + ",\"status\":\"" + p.getStatus()
                + "\",\"items\":" + p.getItems().size() + "}";
    }

    static String currentActor() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        return auth != null && StringUtils.hasText(auth.getName()) ? auth.getName() : "System";
    }
}
