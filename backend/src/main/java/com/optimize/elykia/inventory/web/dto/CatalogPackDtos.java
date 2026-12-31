package com.optimize.elykia.inventory.web.dto;

import com.optimize.elykia.inventory.domain.CatalogPackStatus;
import com.optimize.elykia.inventory.domain.CatalogPackUsage;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;

public final class CatalogPackDtos {

    private CatalogPackDtos() {
    }

    public record ItemRequest(
            Long articleId,
            String salePackMode,
            String packLabel,
            Integer unitsPerPack,
            Integer quantity,
            String slotLabel,
            Long defaultArticleId,
            List<VariantRequest> variants
    ) {
        /** Poste à un seul article : le défaut, sans libellé propre. */
        public ItemRequest(Long articleId, String salePackMode, String packLabel, Integer unitsPerPack,
                           Integer quantity) {
            this(articleId, salePackMode, packLabel, unitsPerPack, quantity, null, null, null);
        }
    }

    public record VariantRequest(
            Long articleId,
            Integer sortOrder
    ) {
    }

    public record SaveRequest(
            String code,
            String name,
            String description,
            String imageObjectKey,
            String category,
            Set<CatalogPackUsage> usages,
            List<ItemRequest> items
    ) {
    }

    public record ItemView(
            Long id,
            Long articleId,
            String articleName,
            String salePackMode,
            String packLabel,
            int unitsPerPack,
            int quantity,
            boolean articleEnabled,
            String slotLabel,
            Long defaultArticleId,
            List<VariantView> variants
    ) {
    }

    public record VariantView(
            Long articleId,
            String articleName,
            int sortOrder,
            boolean articleEnabled
    ) {
    }

    public record VersionView(
            Long id,
            int versionNumber,
            LocalDateTime createdAt,
            String createdBy,
            List<ItemView> items
    ) {
    }

    public record PackView(
            Long id,
            String code,
            String name,
            String description,
            String imageObjectKey,
            String category,
            CatalogPackStatus status,
            Long currentVersionId,
            int currentVersionNumber,
            Set<CatalogPackUsage> usages,
            boolean usedByOffer,
            List<ItemView> items,
            List<VersionView> versions,
            List<String> warnings
    ) {
    }

    public record HistoryView(
            Long id,
            Long catalogPackId,
            String action,
            String actor,
            LocalDateTime occurredAt,
            String reason
    ) {
    }
}
