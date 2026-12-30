package com.optimize.elykia.inventory.application;

import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.common.entities.exception.ResourceNotFoundException;
import com.optimize.elykia.inventory.api.PackPriceAllocation;
import com.optimize.elykia.inventory.api.PackTontineReferencePrice;
import com.optimize.elykia.inventory.domain.*;
import com.optimize.elykia.inventory.infrastructure.persistence.ArticlesRepository;
import com.optimize.elykia.inventory.infrastructure.persistence.PackOfferRepository;
import com.optimize.elykia.inventory.web.dto.PackOfferDtos;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * Base du Module 10 : répartition du prix d'un pack selon l'opération et offres crédit / comptant
 * en brouillon. Aucune vente, aucun stock, aucune écriture de caisse.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class PackOfferService {

    private final PackOfferRepository offerRepository;
    private final ArticlesRepository articlesRepository;
    private final CatalogPackService catalogPackService;
    private final PackTontineReferencePrice tontinePrice;
    private final Clock clock;

    public PackOfferDtos.Allocation allocate(Long catalogPackId, PackOperation operation,
                                             BigDecimal packPrice, Long agencyId) {
        requireAmount(packPrice);
        CatalogPack catalog = requireUsable(catalogPackId, operation);
        CatalogPackVersion version = catalogPackService.requireCurrentVersion(catalog);
        List<Articles> articles = new ArrayList<>();
        List<BigDecimal> units = new ArrayList<>();
        List<BigDecimal> amounts = new ArrayList<>();
        BigDecimal reference = BigDecimal.ZERO.setScale(2);
        for (CatalogPackItem item : version.getItems()) {
            Articles article = articlesRepository.findById(item.getArticleId())
                    .orElseThrow(() -> new ResourceNotFoundException("Article introuvable : " + item.getArticleId()));
            BigDecimal unit = referenceUnitPrice(article, operation, agencyId);
            if (unit.signum() <= 0) {
                throw new CustomValidationException(
                        "L'article « " + article.getName() + " » n'a pas de prix de référence pour cette opération.");
            }
            BigDecimal amount = unit.multiply(BigDecimal.valueOf(item.getQuantity())).setScale(2, RoundingMode.HALF_UP);
            articles.add(article);
            units.add(unit);
            amounts.add(amount);
            reference = reference.add(amount);
        }
        List<BigDecimal> allocated = PackPriceAllocation.prorata(amounts, packPrice);
        List<PackOfferDtos.AllocationLine> lines = new ArrayList<>();
        for (int i = 0; i < articles.size(); i++) {
            lines.add(new PackOfferDtos.AllocationLine(
                    articles.get(i).getId(), articles.get(i).getName(), version.getItems().get(i).getQuantity(),
                    units.get(i), amounts.get(i), allocated.get(i)));
        }
        return new PackOfferDtos.Allocation(catalogPackId, operation,
                packPrice.setScale(0, RoundingMode.HALF_UP).setScale(2), reference, lines);
    }

    public List<PackOfferDtos.OfferView> list(PackOperation operation, Long agencyId) {
        return offerRepository.search(operation, agencyId).stream().map(PackOfferService::toView).toList();
    }

    @Transactional
    public PackOfferDtos.OfferView createDraft(PackOfferDtos.SaveRequest request, Long callerAgencyId) {
        if (request == null || request.catalogPackId() == null || request.operation() == null) {
            throw new CustomValidationException("Le pack et l'opération sont obligatoires.");
        }
        if (request.operation() == PackOperation.TONTINE) {
            throw new CustomValidationException("Les offres tontine se créent dans Tontine > Packs de l'édition.");
        }
        requireAmount(request.packPrice());
        if (callerAgencyId != null && !callerAgencyId.equals(request.agencyId())) {
            throw new CustomValidationException("Accès refusé : l'offre doit porter sur votre agence.");
        }
        if (request.periodStart() != null && request.periodEnd() != null
                && request.periodEnd().isBefore(request.periodStart())) {
            throw new CustomValidationException("La fin de période précède son début.");
        }
        CatalogPack catalog = requireUsable(request.catalogPackId(), request.operation());
        Long versionId = catalogPackService.requireCurrentVersion(catalog).getId();
        if (offerRepository.existsSameScope(versionId, request.operation(), request.agencyId(), request.periodStart())) {
            throw new CustomValidationException("Une offre existe déjà pour ce pack, cette agence et cette période.");
        }
        PackOffer offer = new PackOffer();
        offer.setCatalogPackId(catalog.getId());
        offer.setCatalogPackVersionId(versionId);
        offer.setOperation(request.operation());
        offer.setAgencyId(request.agencyId());
        offer.setPeriodStart(request.periodStart());
        offer.setPeriodEnd(request.periodEnd());
        offer.setPackPrice(request.packPrice().setScale(0, RoundingMode.HALF_UP).setScale(2));
        offer.setCreatedAt(LocalDateTime.now(clock));
        offer.setCreatedBy(currentActor());
        return toView(offerRepository.save(offer));
    }

    /** La vente crédit ou comptant d'un pack n'est pas ouverte : la publication est toujours refusée. */
    public void publish(Long offerId) {
        if (!offerRepository.existsById(offerId)) {
            throw new ResourceNotFoundException("Offre introuvable : " + offerId);
        }
        throw new CustomValidationException(
                "La vente de packs à crédit ou au comptant n'est pas encore ouverte : l'offre reste en brouillon.");
    }

    private BigDecimal referenceUnitPrice(Articles article, PackOperation operation, Long agencyId) {
        BigDecimal price = switch (operation) {
            case TONTINE -> tontinePrice.unitPrice(article, agencyId);
            case CREDIT -> BigDecimal.valueOf(article.getCreditSalePrice());
            case CASH -> BigDecimal.valueOf(article.getSellingPrice());
        };
        return price.setScale(2, RoundingMode.HALF_UP);
    }

    private CatalogPack requireUsable(Long catalogPackId, PackOperation operation) {
        if (operation == null) {
            throw new CustomValidationException("L'opération est obligatoire.");
        }
        CatalogPack catalog = catalogPackService.requirePack(catalogPackId);
        if (catalog.getStatus() != CatalogPackStatus.ACTIVE) {
            throw new CustomValidationException("Seul un pack actif du catalogue peut être proposé.");
        }
        CatalogPackUsage usage = CatalogPackUsage.valueOf(operation.name());
        if (catalog.getUsages() == null || !catalog.getUsages().contains(usage)) {
            throw new CustomValidationException("Ce pack n'est pas autorisé pour cette opération.");
        }
        return catalog;
    }

    private static void requireAmount(BigDecimal packPrice) {
        if (packPrice == null || packPrice.setScale(0, RoundingMode.HALF_UP).signum() <= 0) {
            throw new CustomValidationException("Le prix du pack doit être strictement positif.");
        }
    }

    private static PackOfferDtos.OfferView toView(PackOffer o) {
        return new PackOfferDtos.OfferView(o.getId(), o.getCatalogPackId(), o.getCatalogPackVersionId(),
                o.getOperation(), o.getAgencyId(), o.getPeriodStart(), o.getPeriodEnd(), o.getPackPrice(),
                o.getStatus());
    }

    private static String currentActor() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        return auth != null && StringUtils.hasText(auth.getName()) ? auth.getName() : "System";
    }
}
