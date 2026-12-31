package com.optimize.elykia.tontine.application;

import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.common.entities.exception.ResourceNotFoundException;
import com.optimize.elykia.inventory.application.CatalogPackService;
import com.optimize.elykia.inventory.domain.*;
import com.optimize.elykia.inventory.infrastructure.persistence.ArticlesRepository;
import com.optimize.elykia.tontine.domain.*;
import com.optimize.elykia.tontine.infrastructure.persistence.TontinePackRepository;
import com.optimize.elykia.tontine.infrastructure.persistence.TontineSessionRepository;
import com.optimize.elykia.tontine.web.dto.TontinePackDtos;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;

/**
 * Offres d'édition (V2-C2) : un pack du catalogue proposé sur une édition avec son prix, sa mise,
 * ses agences, sa fenêtre d'adhésion et son quota. La composition n'est pas ressaisie (CH-18 B).
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class TontinePackOfferService {

    private final TontinePackRepository packRepository;
    private final TontineSessionRepository sessionRepository;
    private final ArticlesRepository articlesRepository;
    private final CatalogPackService catalogPackService;
    private final TontinePackCatalogService packService;
    private final TontineSettings settings;
    private final Clock clock;

    public TontinePackDtos.OfferPreview preview(Long catalogPackId, BigDecimal packPrice, Long agencyId) {
        CatalogPack catalog = requireOfferable(catalogPackId);
        CatalogPackVersion version = catalogPackService.requireCurrentVersion(catalog);
        List<TontinePackDtos.OfferPreviewLine> lines = new ArrayList<>();
        BigDecimal retail = TontineMoney.ZERO;
        for (CatalogPackItem item : version.getItems()) {
            Articles article = articlesRepository.findById(item.getArticleId())
                    .orElseThrow(() -> new ResourceNotFoundException("Article introuvable : " + item.getArticleId()));
            BigDecimal unitPrice = packService.resolveTontineUnitPrice(article, agencyId);
            BigDecimal amount = unitPrice.multiply(BigDecimal.valueOf(item.getQuantity()))
                    .setScale(2, RoundingMode.HALF_UP);
            retail = retail.add(amount);
            List<TontinePackDtos.OfferPreviewVariant> variants = new ArrayList<>();
            for (CatalogPackItemVariant variant : item.getVariants()) {
                if (variant.getArticleId().equals(item.getArticleId())) {
                    continue;
                }
                Articles other = articlesRepository.findById(variant.getArticleId())
                        .orElseThrow(() -> new ResourceNotFoundException(
                                "Article introuvable : " + variant.getArticleId()));
                BigDecimal otherPrice = packService.resolveTontineUnitPrice(other, agencyId);
                Long comparisonAgency = TontinePackCatalogService.comparisonAgency(agencyId);
                boolean samePrice = packService.resolveTontineUnitPrice(other, comparisonAgency)
                        .compareTo(packService.resolveTontineUnitPrice(article, comparisonAgency)) == 0;
                variants.add(new TontinePackDtos.OfferPreviewVariant(variant.getArticleName(), otherPrice, samePrice));
            }
            lines.add(new TontinePackDtos.OfferPreviewLine(
                    item.getArticleName(), item.getQuantity(), unitPrice, amount, item.getSlotLabel(), variants));
        }
        BigDecimal proposed = packPrice != null && packPrice.signum() > 0
                ? TontinePackAllocator.computeAssociatedDailyStake(packPrice, settings.packMinDailyStake())
                : null;
        return new TontinePackDtos.OfferPreview(catalog.getId(), catalog.getCode(), catalog.getName(),
                version.getVersionNumber(), retail, proposed, lines);
    }

    @Transactional
    public TontinePackDtos.PackView createOffer(TontinePackDtos.SaveOfferRequest request) {
        validateRequest(request);
        TontineSession session = requireOpenSession(request.tontineSessionId());
        CatalogPack catalog = requireOfferable(request.catalogPackId());
        assertNotOffered(session.getId(), catalog, null);
        LocalDateTime now = LocalDateTime.now(clock);
        String actor = TontinePackCatalogService.currentActor();

        TontinePack offer = new TontinePack();
        offer.setTontineSessionId(session.getId());
        offer.setStatus(TontinePackStatus.DRAFT);
        offer.setCreatedAt(now);
        offer.setCreatedBy(actor);
        apply(offer, session, catalog, request);
        offer.setUpdatedAt(now);
        offer.setUpdatedBy(actor);
        TontinePack saved = packRepository.save(offer);
        packService.recordHistory(saved.getId(), "CREATED", null, TontinePackCatalogService.summaryJson(saved),
                actor, now, "Offre ajoutée depuis le catalogue");
        return packService.toView(saved, true);
    }

    @Transactional
    public TontinePackDtos.PackView updateOffer(Long offerId, TontinePackDtos.SaveOfferRequest request) {
        validateRequest(request);
        TontinePack offer = packService.requirePack(offerId);
        if (offer.getStatus() != TontinePackStatus.DRAFT) {
            throw new CustomValidationException("Une offre publiée ou fermée est figée.");
        }
        if (!offer.getTontineSessionId().equals(request.tontineSessionId())
                || !offer.getCatalogPackId().equals(request.catalogPackId())) {
            throw new CustomValidationException("L'édition et le pack du catalogue d'une offre ne changent pas.");
        }
        TontineSession session = requireOpenSession(offer.getTontineSessionId());
        CatalogPack catalog = requireOfferable(offer.getCatalogPackId());
        String oldSummary = TontinePackCatalogService.summaryJson(offer);
        LocalDateTime now = LocalDateTime.now(clock);
        String actor = TontinePackCatalogService.currentActor();
        apply(offer, session, catalog, request);
        offer.setUpdatedAt(now);
        offer.setUpdatedBy(actor);
        TontinePack saved = packRepository.save(offer);
        packService.recordHistory(saved.getId(), "UPDATED", oldSummary,
                TontinePackCatalogService.summaryJson(saved), actor, now, "Mise à jour de l'offre");
        return packService.toView(saved, true);
    }

    /**
     * Reprise d'édition (RG-19, RG-20) : offres en brouillon sur les mêmes packs, aux prix tontine du moment.
     * L'édition d'origine n'est pas modifiée. Le prix repris est plafonné à la nouvelle valeur au détail.
     */
    @Transactional
    public TontinePackDtos.CarryOverResult carryOver(TontinePackDtos.CarryOverRequest request) {
        if (request == null || request.sourceSessionId() == null || request.targetSessionId() == null) {
            throw new CustomValidationException("Choisissez l'édition d'origine et l'édition de destination.");
        }
        if (request.sourceSessionId().equals(request.targetSessionId())) {
            throw new CustomValidationException("L'édition de destination doit être différente de l'origine.");
        }
        TontineSession target = requireOpenSession(request.targetSessionId());
        List<TontinePackDtos.PackView> created = new ArrayList<>();
        List<TontinePackDtos.CarryOverSkipped> skipped = new ArrayList<>();
        LocalDateTime now = LocalDateTime.now(clock);
        String actor = TontinePackCatalogService.currentActor();

        for (TontinePack source : packRepository.findByTontineSessionIdOrderByPackPriceAsc(request.sourceSessionId())) {
            if (source.getStatus() == TontinePackStatus.ARCHIVED) {
                continue;
            }
            try {
                CatalogPack catalog = catalogPackService.requirePack(source.getCatalogPackId());
                if (catalog.getStatus() == CatalogPackStatus.ARCHIVED) {
                    throw new CustomValidationException("Le pack du catalogue est archivé.");
                }
                assertNotOffered(target.getId(), catalog, null);
                BigDecimal retail = preview(catalog, source);
                BigDecimal price = source.getPackPrice().min(retail);
                BigDecimal proposed = TontinePackAllocator.computeAssociatedDailyStake(
                        price, settings.packMinDailyStake());
                BigDecimal stake = TontinePackAllocator.isStakeStep(source.getAssociatedDailyStake())
                        ? source.getAssociatedDailyStake().max(proposed)
                        : proposed;

                TontinePack offer = new TontinePack();
                offer.setTontineSessionId(target.getId());
                offer.setStatus(TontinePackStatus.DRAFT);
                offer.setCreatedAt(now);
                offer.setCreatedBy(actor);
                offer.setUpdatedAt(now);
                offer.setUpdatedBy(actor);
                apply(offer, target, catalog, new TontinePackDtos.SaveOfferRequest(
                        target.getId(), catalog.getId(), price, stake, source.isScopeAllAgencies(),
                        new HashSet<>(source.getAgencyIds()), source.getQuota(), null, null));
                TontinePack saved = packRepository.save(offer);
                packService.recordHistory(saved.getId(), "CARRIED_OVER", null,
                        TontinePackCatalogService.summaryJson(saved), actor, now,
                        "Reprise de l'offre #" + source.getId());
                created.add(packService.toView(saved, true));
            } catch (CustomValidationException e) {
                skipped.add(new TontinePackDtos.CarryOverSkipped(source.getCode(), source.getName(), e.getMessage()));
            }
        }
        return new TontinePackDtos.CarryOverResult(created, skipped);
    }

    private BigDecimal preview(CatalogPack catalog, TontinePack source) {
        Long agencyId = !source.isScopeAllAgencies() && source.getAgencyIds().size() == 1
                ? source.getAgencyIds().iterator().next()
                : null;
        BigDecimal retail = TontineMoney.ZERO;
        for (CatalogPackItem item : catalogPackService.requireCurrentVersion(catalog).getItems()) {
            Articles article = articlesRepository.findById(item.getArticleId())
                    .orElseThrow(() -> new CustomValidationException(
                            "L'article « " + item.getArticleName() + " » n'existe plus."));
            retail = retail.add(packService.resolveTontineUnitPrice(article, agencyId)
                    .multiply(BigDecimal.valueOf(item.getQuantity())));
        }
        return retail.setScale(0, RoundingMode.FLOOR).setScale(2, RoundingMode.UNNECESSARY);
    }

    private void apply(TontinePack offer, TontineSession session, CatalogPack catalog,
                       TontinePackDtos.SaveOfferRequest request) {
        validateWindow(session, request.enrollmentStartDate(), request.enrollmentEndDate());
        CatalogPackVersion version = catalogPackService.requireCurrentVersion(catalog);
        List<TontinePackDtos.PackItemRequest> items = version.getItems().stream()
                .map(i -> new TontinePackDtos.PackItemRequest(
                        i.getArticleId(), i.getSalePackMode(), i.getPackLabel(), i.getUnitsPerPack(), i.getQuantity(),
                        i.getSlotLabel(),
                        i.getVariants().stream().map(CatalogPackItemVariant::getArticleId).toList()))
                .toList();
        offer.setCode(catalog.getCode());
        offer.setCatalogPackId(catalog.getId());
        offer.setCatalogPackVersionId(version.getId());
        packService.applyCompositionAndPricing(offer, new TontinePackDtos.SavePackRequest(
                session.getId(), catalog.getCode(), catalog.getName(), catalog.getDescription(),
                catalog.getImageObjectKey(), request.scopeAllAgencies(), request.agencyIds(),
                request.packPrice(), request.quota(), items));
        offer.setEnrollmentStartDate(request.enrollmentStartDate());
        offer.setEnrollmentEndDate(request.enrollmentEndDate());

        BigDecimal proposed = offer.getAssociatedDailyStake();
        BigDecimal stake = request.associatedDailyStake();
        if (stake != null) {
            if (!TontinePackAllocator.isStakeStep(stake) || stake.compareTo(proposed) < 0) {
                throw new CustomValidationException(
                        "La mise doit être un multiple de 100 au moins égal à " + proposed.intValue()
                                + " FCFA par jour.");
            }
            offer.setAssociatedDailyStake(stake.setScale(2, RoundingMode.HALF_UP));
        }
    }

    private static void validateRequest(TontinePackDtos.SaveOfferRequest request) {
        if (request == null || request.tontineSessionId() == null || request.catalogPackId() == null) {
            throw new CustomValidationException("L'édition et le pack du catalogue sont obligatoires.");
        }
        if (request.packPrice() == null || request.packPrice().signum() <= 0) {
            throw new CustomValidationException("Le prix du pack doit être strictement positif.");
        }
        if (request.quota() != null && request.quota() <= 0) {
            throw new CustomValidationException("Le quota doit être strictement positif, ou vide pour illimité.");
        }
    }

    private static void validateWindow(TontineSession session, LocalDate start, LocalDate end) {
        if (start != null && end != null && end.isBefore(start)) {
            throw new CustomValidationException("La fin d'adhésion précède son début.");
        }
        LocalDate sessionStart = session.getStartDate();
        LocalDate sessionEnd = session.effectiveEndDate();
        for (LocalDate date : new LocalDate[]{start, end}) {
            if (date != null && ((sessionStart != null && date.isBefore(sessionStart))
                    || (sessionEnd != null && date.isAfter(sessionEnd)))) {
                throw new CustomValidationException("Les dates d'adhésion doivent rester dans celles de l'édition.");
            }
        }
    }

    private TontineSession requireOpenSession(Long sessionId) {
        TontineSession session = sessionRepository.findById(sessionId)
                .orElseThrow(() -> new ResourceNotFoundException("Édition de tontine introuvable : " + sessionId));
        if (session.getStatus() != TontineSessionStatus.ACTIVE) {
            throw new CustomValidationException("Cette édition est clôturée : ses offres ne changent plus.");
        }
        return session;
    }

    private CatalogPack requireOfferable(Long catalogPackId) {
        CatalogPack catalog = catalogPackService.requirePack(catalogPackId);
        if (catalog.getStatus() != CatalogPackStatus.ACTIVE) {
            throw new CustomValidationException("Seul un pack actif du catalogue peut être proposé.");
        }
        if (catalog.getUsages() == null || !catalog.getUsages().contains(CatalogPackUsage.TONTINE)) {
            throw new CustomValidationException("Ce pack n'est pas autorisé pour la tontine.");
        }
        return catalog;
    }

    private void assertNotOffered(Long sessionId, CatalogPack catalog, Long offerId) {
        if (packRepository.existsByTontineSessionIdAndCatalogPackIdAndStatusNot(
                sessionId, catalog.getId(), TontinePackStatus.ARCHIVED)
                || packRepository.existsByTontineSessionIdAndCodeIgnoreCaseAndStatusNot(
                sessionId, catalog.getCode(), TontinePackStatus.ARCHIVED)) {
            throw new CustomValidationException(
                    "Cette édition propose déjà le pack « " + catalog.getCode() + " ».");
        }
    }
}
