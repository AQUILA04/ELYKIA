package com.optimize.elykia.inventory.application;

import com.optimize.common.entities.enums.State;
import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.common.entities.exception.ResourceNotFoundException;
import com.optimize.common.securities.security.agency.AgencyContext;
import com.optimize.elykia.inventory.api.WarehouseStockPort;
import com.optimize.elykia.inventory.domain.ArticleSubstitute;
import com.optimize.elykia.inventory.domain.Articles;
import com.optimize.elykia.inventory.infrastructure.persistence.ArticleSubstituteRepository;
import com.optimize.elykia.inventory.infrastructure.persistence.ArticlesRepository;
import com.optimize.elykia.inventory.spi.CommercialSubstituteAvailabilityPort;
import com.optimize.elykia.inventory.web.dto.ArticleSubstituteDto;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;

/**
 * Gestion des substituts d'articles en rupture.
 * <ul>
 *     <li>Règle stricte : un article et ses substituts partagent le même {@code Articles.type} normalisé.</li>
 *     <li>Disponibilité lue exclusivement sur le stock canonique ({@link WarehouseStockPort} ou
 *     {@link CommercialSubstituteAvailabilityPort}), jamais sur {@code Articles.stockQuantity}.</li>
 *     <li>Chaque substitut conserve son propre prix de vente.</li>
 * </ul>
 */
@Service
@RequiredArgsConstructor
public class ArticleSubstituteService {

    private final ArticleSubstituteRepository substituteRepository;
    private final ArticlesRepository articlesRepository;
    private final WarehouseStockPort warehouseStockPort;

    private CommercialSubstituteAvailabilityPort commercialAvailabilityPort;

    @Autowired(required = false)
    public void setCommercialAvailabilityPort(CommercialSubstituteAvailabilityPort commercialAvailabilityPort) {
        this.commercialAvailabilityPort = commercialAvailabilityPort;
    }

    public static String normalizeType(String type) {
        if (!StringUtils.hasText(type)) {
            return "";
        }
        return type.trim().replaceAll("\\s+", " ").toUpperCase(Locale.ROOT);
    }

    @Transactional(readOnly = true)
    public List<ArticleSubstituteDto> listConfigured(Long articleId) {
        requireArticle(articleId);
        Long agencyId = resolveAgencyId();
        return substituteRepository.findByArticleIdOrdered(articleId).stream()
                .map(link -> {
                    Articles sub = link.getSubstituteArticle();
                    int avail = warehouseAvailable(agencyId, sub.getId());
                    return ArticleSubstituteDto.of(sub, avail, 1, link.getSortOrder());
                })
                .toList();
    }

    @Transactional(readOnly = true)
    public List<ArticleSubstituteDto> listSameTypeCandidates(Long articleId) {
        Articles source = requireArticle(articleId);
        String expectedType = normalizeType(source.getType());
        if (expectedType.isEmpty()) {
            return List.of();
        }
        Long agencyId = resolveAgencyId();
        return articlesRepository.findAll().stream()
                .filter(a -> a.getState() == State.ENABLED)
                .filter(a -> !Objects.equals(a.getId(), articleId))
                .filter(a -> expectedType.equals(normalizeType(a.getType())))
                .map(a -> ArticleSubstituteDto.of(a, warehouseAvailable(agencyId, a.getId()), 1, 0))
                .toList();
    }

    @Transactional
    public List<ArticleSubstituteDto> replaceSubstitutes(Long articleId, List<Long> substituteArticleIds) {
        Articles source = requireArticle(articleId);
        String sourceType = normalizeType(source.getType());
        if (sourceType.isEmpty()) {
            throw new CustomValidationException(
                    "L'article doit avoir un type renseigné avant de lui associer des substituts.");
        }

        List<Long> orderedUnique = new ArrayList<>();
        Set<Long> seen = new LinkedHashSet<>();
        if (substituteArticleIds != null) {
            for (Long subId : substituteArticleIds) {
                if (subId == null) {
                    continue;
                }
                if (Objects.equals(subId, articleId)) {
                    throw new CustomValidationException("Un article ne peut pas être son propre substitut.");
                }
                if (seen.add(subId)) {
                    orderedUnique.add(subId);
                }
            }
        }

        List<ArticleSubstitute> links = new ArrayList<>();
        int order = 0;
        for (Long subId : orderedUnique) {
            Articles sub = requireArticle(subId);
            String subType = normalizeType(sub.getType());
            if (!sourceType.equals(subType)) {
                throw new CustomValidationException(
                        "Le substitut « " + sub.getCommercialName() + " » (type " + sub.getType()
                                + ") n'a pas le même type que l'article d'origine (type " + source.getType() + ").");
            }
            links.add(new ArticleSubstitute(source, sub, order++));
        }

        substituteRepository.deleteByArticleId(articleId);
        substituteRepository.flush();
        if (!links.isEmpty()) {
            substituteRepository.saveAllAndFlush(links);
        }

        return listConfigured(articleId);
    }

    /**
     * Empêche le changement de type d'un article tant qu'il est lié à des substituts
     * (en tant que source ou cible).
     */
    @Transactional(readOnly = true)
    public void assertTypeChangeCompatible(Long articleId, String oldType, String newType) {
        if (articleId == null || normalizeType(oldType).equals(normalizeType(newType))) {
            return;
        }
        if (substituteRepository.existsByArticle_IdOrSubstituteArticle_Id(articleId, articleId)) {
            throw new CustomValidationException(
                    "Impossible de modifier le type de cet article tant que des substituts y sont liés. "
                            + "Retirez d'abord les liens de substitution.");
        }
    }

    /**
     * Retourne les substituts de même type ayant au moins 1 unité disponible sur le canal demandé
     * (stock commercial CREDIT / TONTINE ou stock magasin de l'agence).
     */
    @Transactional(readOnly = true)
    public List<ArticleSubstituteDto> findAvailableSubstitutes(
            Long articleId,
            String channel,
            String commercialUsername,
            Integer requestedQuantity) {
        return findAvailableSubstitutes(articleId, channel, commercialUsername, requestedQuantity, null);
    }

    /** Variante pour un appelant sans agence de travail (espace client) : le stock lu est celui de {@code requestedAgencyId}. */
    public List<ArticleSubstituteDto> findAvailableSubstitutes(
            Long articleId,
            String channel,
            String commercialUsername,
            Integer requestedQuantity,
            Long requestedAgencyId) {
        Articles source = requireArticle(articleId);
        String expectedType = normalizeType(source.getType());
        int qty = requestedQuantity != null && requestedQuantity > 0 ? requestedQuantity : 1;
        Long agencyId = requestedAgencyId != null ? requestedAgencyId : resolveAgencyId();
        boolean commercialChannel = isCommercialChannel(channel);

        List<ArticleSubstitute> configured = substituteRepository.findByArticleIdOrdered(articleId);
        List<ArticleSubstituteDto> available = new ArrayList<>();
        for (ArticleSubstitute link : configured) {
            Articles sub = link.getSubstituteArticle();
            if (sub == null || sub.getState() != State.ENABLED) {
                continue;
            }
            if (!expectedType.equals(normalizeType(sub.getType()))) {
                continue;
            }
            int avail = commercialChannel
                    ? commercialAvailable(commercialUsername, sub.getId(), channel)
                    : warehouseAvailable(agencyId, sub.getId());
            if (avail >= 1) {
                available.add(ArticleSubstituteDto.of(sub, avail, qty, link.getSortOrder()));
            }
        }
        return available;
    }

    private boolean isCommercialChannel(String channel) {
        if (!StringUtils.hasText(channel)) {
            return false;
        }
        String upper = channel.trim().toUpperCase(Locale.ROOT);
        return "CREDIT".equals(upper) || "TONTINE".equals(upper) || "COMMERCIAL_CREDIT".equals(upper)
                || "COMMERCIAL_TONTINE".equals(upper);
    }

    private int commercialAvailable(String commercialUsername, Long articleId, String channel) {
        if (commercialAvailabilityPort == null || !StringUtils.hasText(commercialUsername)) {
            return 0;
        }
        String activity = channel != null && channel.toUpperCase(Locale.ROOT).contains("TONTINE")
                ? "TONTINE"
                : "CREDIT";
        return Math.max(0, commercialAvailabilityPort.availableForSale(commercialUsername, articleId, activity));
    }

    private int warehouseAvailable(Long agencyId, Long articleId) {
        if (warehouseStockPort == null || articleId == null) {
            return 0;
        }
        if (agencyId != null) {
            return Math.max(0, warehouseStockPort.getAvailableQuantity(agencyId, articleId));
        }
        return Math.max(0, warehouseStockPort.getTotalAvailableAcrossAgencies(articleId));
    }

    private Long resolveAgencyId() {
        Long current = AgencyContext.getCurrentAgencyId();
        if (current != null) {
            return current;
        }
        return warehouseStockPort != null ? warehouseStockPort.resolveAgencyId(null) : null;
    }

    private Articles requireArticle(Long articleId) {
        return articlesRepository.findById(articleId)
                .orElseThrow(() -> new ResourceNotFoundException("Article introuvable : " + articleId));
    }
}
