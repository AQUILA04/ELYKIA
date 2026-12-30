package com.optimize.elykia.inventory.application;

import com.optimize.common.entities.enums.State;
import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.common.entities.exception.ResourceNotFoundException;
import com.optimize.elykia.inventory.api.CatalogPackOfferUsage;
import com.optimize.elykia.inventory.domain.*;
import com.optimize.elykia.inventory.infrastructure.persistence.ArticlesRepository;
import com.optimize.elykia.inventory.infrastructure.persistence.CatalogPackHistoryRepository;
import com.optimize.elykia.inventory.infrastructure.persistence.CatalogPackRepository;
import com.optimize.elykia.inventory.infrastructure.persistence.CatalogPackVersionRepository;
import com.optimize.elykia.inventory.web.dto.CatalogPackDtos;
import com.optimize.elykia.shared.web.PageResponse;
import com.optimize.elykia.shared.web.SortWhitelist;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.*;

/**
 * Catalogue commun des packs (Stock &gt; Packs). Pas de prix de vente :
 * le prix appartient à l'offre d'opération (lot V2-C2).
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class CatalogPackService {

    private static final SortWhitelist SORT = SortWhitelist.of("id", "code", "name", "status", "updatedAt");

    private final CatalogPackRepository packRepository;
    private final CatalogPackVersionRepository versionRepository;
    private final CatalogPackHistoryRepository historyRepository;
    private final ArticlesRepository articlesRepository;
    private final ObjectProvider<CatalogPackOfferUsage> offerUsage;
    private final Clock clock;

    public PageResponse<CatalogPackDtos.PackView> list(CatalogPackStatus status, String query, Pageable pageable) {
        Pageable safe = SORT.apply(pageable);
        String q = StringUtils.hasText(query) ? query.trim() : null;
        Page<CatalogPack> page = packRepository.search(status, q, safe);
        return PageResponse.of(page.map(this::toView));
    }

    public CatalogPackDtos.PackView get(Long id) {
        return toView(requirePack(id));
    }

    public List<CatalogPackDtos.HistoryView> history(Long id) {
        requirePack(id);
        return historyRepository.findByCatalogPackIdOrderByOccurredAtDesc(id).stream()
                .map(h -> new CatalogPackDtos.HistoryView(
                        h.getId(), h.getCatalogPackId(), h.getAction(), h.getActor(), h.getOccurredAt(), h.getReason()))
                .toList();
    }

    public CatalogPack requirePack(Long id) {
        return packRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Pack catalogue introuvable : " + id));
    }

    public CatalogPackVersion requireVersion(Long versionId) {
        return versionRepository.findById(versionId)
                .orElseThrow(() -> new ResourceNotFoundException("Version de pack catalogue introuvable : " + versionId));
    }

    public CatalogPackVersion requireCurrentVersion(CatalogPack pack) {
        if (pack.getCurrentVersionId() == null) {
            throw new CustomValidationException("Le pack catalogue n'a pas de version courante.");
        }
        return requireVersion(pack.getCurrentVersionId());
    }

    @Transactional
    public CatalogPackDtos.PackView createDraft(CatalogPackDtos.SaveRequest request) {
        validateSave(request, true);
        String code = request.code().trim().toUpperCase();
        if (packRepository.existsByCodeIgnoreCase(code)) {
            throw new CustomValidationException("Un pack catalogue avec le code « " + code + " » existe déjà.");
        }
        LocalDateTime now = LocalDateTime.now(clock);
        String actor = currentActor();

        CatalogPack pack = new CatalogPack();
        pack.setCode(code);
        pack.setStatus(CatalogPackStatus.DRAFT);
        pack.setCreatedAt(now);
        pack.setCreatedBy(actor);
        pack.setUpdatedAt(now);
        pack.setUpdatedBy(actor);
        applyHeader(pack, request);
        CatalogPack saved = packRepository.save(pack);

        CatalogPackVersion version = newVersion(saved.getId(), 1, now, actor);
        replaceItems(version, request.items(), false);
        versionRepository.save(version);
        saved.setCurrentVersionId(version.getId());
        packRepository.save(saved);
        recordHistory(saved.getId(), "CREATED", null, summaryJson(saved, version), actor, now, "Création du brouillon");
        return toView(saved);
    }

    @Transactional
    public CatalogPackDtos.PackView update(Long id, CatalogPackDtos.SaveRequest request) {
        CatalogPack pack = requirePack(id);
        if (pack.getStatus() == CatalogPackStatus.ARCHIVED) {
            throw new CustomValidationException("Un pack archivé ne peut plus être modifié.");
        }
        validateSave(request, pack.getStatus() == CatalogPackStatus.DRAFT);
        String newCode = request.code().trim().toUpperCase();
        if (!newCode.equalsIgnoreCase(pack.getCode()) && packRepository.existsByCodeIgnoreCase(newCode)) {
            throw new CustomValidationException("Un pack catalogue avec le code « " + newCode + " » existe déjà.");
        }
        if (pack.getStatus() == CatalogPackStatus.ACTIVE && !newCode.equalsIgnoreCase(pack.getCode())) {
            throw new CustomValidationException("Le code d'un pack actif ne peut pas être modifié.");
        }

        LocalDateTime now = LocalDateTime.now(clock);
        String actor = currentActor();
        CatalogPackVersion current = requireCurrentVersion(pack);
        String oldSummary = summaryJson(pack, current);
        boolean compositionUnchanged = sameComposition(current, request.items());
        boolean headerUnchanged = sameHeader(pack, request, newCode);

        pack.setCode(newCode);
        applyHeader(pack, request);
        pack.setUpdatedAt(now);
        pack.setUpdatedBy(actor);

        if (pack.getStatus() == CatalogPackStatus.DRAFT) {
            replaceItems(current, request.items(), false);
            versionRepository.save(current);
            packRepository.save(pack);
            recordHistory(pack.getId(), "UPDATED", oldSummary, summaryJson(pack, current), actor, now,
                    "Mise à jour du brouillon");
            return toView(pack);
        }

        // Pack actif : toute modification de composition crée une nouvelle version.
        // Les offres déjà liées gardent leur version (RG-09).
        if (compositionUnchanged && headerUnchanged) {
            packRepository.save(pack);
            recordHistory(pack.getId(), "UPDATED", oldSummary, summaryJson(pack, current), actor, now,
                    "Mise à jour de la fiche sans changement de composition");
            return toView(pack);
        }
        if (compositionUnchanged) {
            packRepository.save(pack);
            recordHistory(pack.getId(), "UPDATED", oldSummary, summaryJson(pack, current), actor, now,
                    "Mise à jour de la fiche");
            return toView(pack);
        }

        int nextNumber = versionRepository.findFirstByCatalogPackIdOrderByVersionNumberDesc(pack.getId())
                .map(v -> v.getVersionNumber() + 1)
                .orElse(1);
        CatalogPackVersion next = newVersion(pack.getId(), nextNumber, now, actor);
        replaceItems(next, request.items(), false);
        versionRepository.save(next);
        pack.setCurrentVersionId(next.getId());
        packRepository.save(pack);
        recordHistory(pack.getId(), "VERSIONED", oldSummary, summaryJson(pack, next), actor, now,
                "Nouvelle version " + nextNumber);
        return toView(pack);
    }

    @Transactional
    public CatalogPackDtos.PackView activate(Long id) {
        CatalogPack pack = requirePack(id);
        if (pack.getStatus() == CatalogPackStatus.ARCHIVED) {
            throw new CustomValidationException("Un pack archivé ne peut pas être activé.");
        }
        if (pack.getStatus() == CatalogPackStatus.ACTIVE) {
            throw new CustomValidationException("Ce pack est déjà actif.");
        }
        CatalogPackVersion version = requireCurrentVersion(pack);
        if (version.getItems().size() < 2) {
            throw new CustomValidationException("Un pack doit contenir au moins 2 articles distincts.");
        }
        if (pack.getUsages() == null || pack.getUsages().isEmpty()) {
            throw new CustomValidationException("Indiquez au moins un usage (tontine, crédit ou comptant).");
        }
        requireEnabledArticles(version, true);
        LocalDateTime now = LocalDateTime.now(clock);
        String actor = currentActor();
        pack.setStatus(CatalogPackStatus.ACTIVE);
        pack.setUpdatedAt(now);
        pack.setUpdatedBy(actor);
        packRepository.save(pack);
        recordHistory(pack.getId(), "ACTIVATED", null, summaryJson(pack, version), actor, now, "Activation du pack");
        return toView(pack);
    }

    @Transactional
    public CatalogPackDtos.PackView archive(Long id) {
        CatalogPack pack = requirePack(id);
        if (pack.getStatus() == CatalogPackStatus.ARCHIVED) {
            throw new CustomValidationException("Ce pack est déjà archivé.");
        }
        LocalDateTime now = LocalDateTime.now(clock);
        String actor = currentActor();
        pack.setStatus(CatalogPackStatus.ARCHIVED);
        pack.setUpdatedAt(now);
        pack.setUpdatedBy(actor);
        packRepository.save(pack);
        recordHistory(pack.getId(), "ARCHIVED", null, summaryJson(pack, requireCurrentVersion(pack)), actor, now,
                "Archivage du pack");
        return toView(pack);
    }

    @Transactional
    public void deleteIfUnused(Long id) {
        CatalogPack pack = requirePack(id);
        if (isUsed(pack.getId())) {
            throw new CustomValidationException(
                    "Suppression impossible : ce pack est déjà utilisé par une offre. Archivez-le.");
        }
        if (pack.getStatus() == CatalogPackStatus.ACTIVE) {
            throw new CustomValidationException("Un pack actif inutilisé doit d'abord être archivé.");
        }
        historyRepository.findByCatalogPackIdOrderByOccurredAtDesc(id)
                .forEach(historyRepository::delete);
        pack.setCurrentVersionId(null);
        packRepository.saveAndFlush(pack);
        versionRepository.findByCatalogPackIdOrderByVersionNumberDesc(id)
                .forEach(versionRepository::delete);
        packRepository.delete(pack);
    }

    /**
     * Crée ou réutilise un pack catalogue pour une offre tontine encore saisie
     * par composition (flux actuel, jusqu'au lot V2-C2).
     */
    @Transactional
    public CatalogPack ensureForTontineOffer(
            String code,
            String name,
            String description,
            String imageObjectKey,
            List<CatalogPackDtos.ItemRequest> items,
            boolean activateIfPublished) {
        String normalized = code.trim().toUpperCase();
        Optional<CatalogPack> existing = packRepository.findByCodeIgnoreCase(normalized);
        LocalDateTime now = LocalDateTime.now(clock);
        String actor = currentActor();
        if (existing.isPresent()) {
            CatalogPack pack = existing.get();
            CatalogPackVersion current = requireCurrentVersion(pack);
            if (!sameComposition(current, items)) {
                throw new CustomValidationException(
                        "Le code « " + normalized + " » existe déjà au catalogue avec une autre composition.");
            }
            if (pack.getUsages() == null) {
                pack.setUsages(new HashSet<>());
            }
            pack.getUsages().add(CatalogPackUsage.TONTINE);
            if (activateIfPublished && pack.getStatus() == CatalogPackStatus.DRAFT) {
                requireEnabledArticles(current, true);
                pack.setStatus(CatalogPackStatus.ACTIVE);
            }
            pack.setUpdatedAt(now);
            pack.setUpdatedBy(actor);
            return packRepository.save(pack);
        }

        CatalogPackDtos.SaveRequest request = new CatalogPackDtos.SaveRequest(
                normalized, name, description, imageObjectKey, null,
                Set.of(CatalogPackUsage.TONTINE), items);
        CatalogPackDtos.PackView created = createDraft(request);
        CatalogPack pack = requirePack(created.id());
        if (activateIfPublished) {
            activate(pack.getId());
            pack = requirePack(pack.getId());
        }
        return pack;
    }

    /**
     * Aligne un pack catalogue encore brouillon sur la composition d'une offre tontine
     * encore saisie librement (jusqu'à V2-C2). Un pack déjà actif n'est pas réécrit :
     * l'offre brouillon pointe alors vers la version courante après versionnement.
     */
    @Transactional
    public CatalogPack syncFromTontineOffer(
            Long catalogPackId,
            String code,
            String name,
            String description,
            String imageObjectKey,
            List<CatalogPackDtos.ItemRequest> items,
            boolean activateIfPublished) {
        CatalogPack pack = requirePack(catalogPackId);
        CatalogPackDtos.SaveRequest request = new CatalogPackDtos.SaveRequest(
                code, name, description, imageObjectKey, pack.getCategory(),
                pack.getUsages() == null || pack.getUsages().isEmpty()
                        ? Set.of(CatalogPackUsage.TONTINE)
                        : pack.getUsages(),
                items);
        if (pack.getStatus() == CatalogPackStatus.DRAFT) {
            update(pack.getId(), request);
            pack = requirePack(pack.getId());
        } else if (pack.getStatus() == CatalogPackStatus.ACTIVE
                && !sameComposition(requireCurrentVersion(pack), items)) {
            throw new CustomValidationException(
                    "La composition vient du catalogue : modifiez le pack dans Stock > Packs, puis reprenez-le.");
        }
        if (activateIfPublished && pack.getStatus() == CatalogPackStatus.DRAFT) {
            activate(pack.getId());
            pack = requirePack(pack.getId());
        }
        return pack;
    }

    public boolean hasDisabledArticle(Long versionId) {
        CatalogPackVersion version = requireVersion(versionId);
        for (CatalogPackItem item : version.getItems()) {
            Articles article = articlesRepository.findById(item.getArticleId()).orElse(null);
            if (article == null || article.getState() != State.ENABLED) {
                return true;
            }
        }
        return false;
    }

    private void applyHeader(CatalogPack pack, CatalogPackDtos.SaveRequest request) {
        pack.setName(request.name().trim());
        pack.setDescription(StringUtils.hasText(request.description()) ? request.description().trim() : null);
        pack.setImageObjectKey(StringUtils.hasText(request.imageObjectKey()) ? request.imageObjectKey().trim() : null);
        pack.setCategory(StringUtils.hasText(request.category()) ? request.category().trim() : null);
        Set<CatalogPackUsage> usages = request.usages() == null ? new HashSet<>() : new HashSet<>(request.usages());
        if (usages.isEmpty()) {
            throw new CustomValidationException("Indiquez au moins un usage (tontine, crédit ou comptant).");
        }
        pack.setUsages(usages);
    }

    private CatalogPackVersion newVersion(Long packId, int number, LocalDateTime now, String actor) {
        CatalogPackVersion version = new CatalogPackVersion();
        version.setCatalogPackId(packId);
        version.setVersionNumber(number);
        version.setCreatedAt(now);
        version.setCreatedBy(actor);
        return versionRepository.save(version);
    }

    private void replaceItems(CatalogPackVersion version, List<CatalogPackDtos.ItemRequest> items, boolean requireEnabled) {
        version.getItems().clear();
        Set<Long> seen = new HashSet<>();
        for (CatalogPackDtos.ItemRequest itemReq : items) {
            if (itemReq.articleId() == null || !seen.add(itemReq.articleId())) {
                throw new CustomValidationException("Chaque article d'un pack doit être distinct.");
            }
            int qty = itemReq.quantity() != null ? itemReq.quantity() : 0;
            if (qty <= 0) {
                throw new CustomValidationException("La quantité d'un article de pack doit être strictement positive.");
            }
            Articles article = articlesRepository.findById(itemReq.articleId())
                    .orElseThrow(() -> new ResourceNotFoundException("Article introuvable : " + itemReq.articleId()));
            if (requireEnabled && article.getState() != State.ENABLED) {
                throw new CustomValidationException(
                        "L'article « " + article.getName() + " » est désactivé et bloque l'activation.");
            }
            CatalogPackItem item = new CatalogPackItem();
            item.setVersion(version);
            item.setArticleId(article.getId());
            item.setArticleName(article.getName());
            item.setSalePackMode(StringUtils.hasText(itemReq.salePackMode()) ? itemReq.salePackMode().trim() : "UNIT");
            item.setPackLabel(StringUtils.hasText(itemReq.packLabel()) ? itemReq.packLabel().trim() : null);
            item.setUnitsPerPack(itemReq.unitsPerPack() != null && itemReq.unitsPerPack() > 0 ? itemReq.unitsPerPack() : 1);
            item.setQuantity(qty);
            version.getItems().add(item);
        }
    }

    private void requireEnabledArticles(CatalogPackVersion version, boolean blocking) {
        for (CatalogPackItem item : version.getItems()) {
            Articles article = articlesRepository.findById(item.getArticleId()).orElse(null);
            if (article == null || article.getState() != State.ENABLED) {
                if (blocking) {
                    String name = article != null ? article.getName() : ("#" + item.getArticleId());
                    throw new CustomValidationException(
                            "L'article « " + name + " » est désactivé et bloque l'activation.");
                }
            }
        }
    }

    private void validateSave(CatalogPackDtos.SaveRequest request, boolean requireTwoItems) {
        if (request == null) {
            throw new CustomValidationException("Le pack est obligatoire.");
        }
        if (!StringUtils.hasText(request.code()) || !StringUtils.hasText(request.name())) {
            throw new CustomValidationException("Le code et le nom du pack sont obligatoires.");
        }
        if (request.items() == null || request.items().isEmpty()) {
            throw new CustomValidationException("La composition du pack est obligatoire.");
        }
        if (requireTwoItems && request.items().size() < 2) {
            throw new CustomValidationException("Un pack doit comporter au moins 2 articles distincts.");
        }
        if (request.usages() == null || request.usages().isEmpty()) {
            throw new CustomValidationException("Indiquez au moins un usage (tontine, crédit ou comptant).");
        }
    }

    private boolean sameComposition(CatalogPackVersion version, List<CatalogPackDtos.ItemRequest> items) {
        if (items == null || version.getItems().size() != items.size()) {
            return false;
        }
        Map<Long, CatalogPackItem> byArticle = new HashMap<>();
        for (CatalogPackItem item : version.getItems()) {
            byArticle.put(item.getArticleId(), item);
        }
        for (CatalogPackDtos.ItemRequest req : items) {
            CatalogPackItem existing = byArticle.get(req.articleId());
            if (existing == null) {
                return false;
            }
            int qty = req.quantity() != null ? req.quantity() : 0;
            int units = req.unitsPerPack() != null && req.unitsPerPack() > 0 ? req.unitsPerPack() : 1;
            String mode = StringUtils.hasText(req.salePackMode()) ? req.salePackMode().trim() : "UNIT";
            if (existing.getQuantity() != qty || existing.getUnitsPerPack() != units
                    || !mode.equals(existing.getSalePackMode())) {
                return false;
            }
        }
        return true;
    }

    private boolean sameHeader(CatalogPack pack, CatalogPackDtos.SaveRequest request, String newCode) {
        return newCode.equalsIgnoreCase(pack.getCode())
                && request.name().trim().equals(pack.getName())
                && Objects.equals(
                StringUtils.hasText(request.description()) ? request.description().trim() : null,
                pack.getDescription())
                && Objects.equals(
                StringUtils.hasText(request.category()) ? request.category().trim() : null,
                pack.getCategory())
                && Objects.equals(request.usages(), pack.getUsages());
    }

    private CatalogPackDtos.PackView toView(CatalogPack pack) {
        CatalogPackVersion current = pack.getCurrentVersionId() != null
                ? versionRepository.findById(pack.getCurrentVersionId()).orElse(null)
                : null;
        List<CatalogPackDtos.VersionView> versions = versionRepository
                .findByCatalogPackIdOrderByVersionNumberDesc(pack.getId())
                .stream()
                .map(this::toVersionView)
                .toList();
        return new CatalogPackDtos.PackView(
                pack.getId(),
                pack.getCode(),
                pack.getName(),
                pack.getDescription(),
                pack.getImageObjectKey(),
                pack.getCategory(),
                pack.getStatus(),
                pack.getCurrentVersionId(),
                current != null ? current.getVersionNumber() : 0,
                pack.getUsages() != null ? Set.copyOf(pack.getUsages()) : Set.of(),
                isUsed(pack.getId()),
                current != null ? toVersionView(current).items() : List.of(),
                versions);
    }

    private CatalogPackDtos.VersionView toVersionView(CatalogPackVersion version) {
        List<CatalogPackDtos.ItemView> items = version.getItems().stream()
                .map(i -> {
                    Articles article = articlesRepository.findById(i.getArticleId()).orElse(null);
                    boolean enabled = article != null && article.getState() == State.ENABLED;
                    return new CatalogPackDtos.ItemView(
                            i.getId(), i.getArticleId(), i.getArticleName(), i.getSalePackMode(),
                            i.getPackLabel(), i.getUnitsPerPack(), i.getQuantity(), enabled);
                })
                .toList();
        return new CatalogPackDtos.VersionView(
                version.getId(), version.getVersionNumber(), version.getCreatedAt(), version.getCreatedBy(), items);
    }

    private boolean isUsed(Long catalogPackId) {
        CatalogPackOfferUsage usage = offerUsage.getIfAvailable();
        return usage != null && usage.isUsed(catalogPackId);
    }

    private void recordHistory(Long packId, String action, String oldJson, String newJson,
                               String actor, LocalDateTime now, String reason) {
        CatalogPackHistory history = new CatalogPackHistory();
        history.setCatalogPackId(packId);
        history.setAction(action);
        history.setOldJson(oldJson);
        history.setNewJson(newJson);
        history.setActor(actor);
        history.setOccurredAt(now);
        history.setReason(reason);
        historyRepository.save(history);
    }

    private static String summaryJson(CatalogPack pack, CatalogPackVersion version) {
        String safeCode = pack.getCode() == null ? "" : pack.getCode().replace("\\", "\\\\").replace("\"", "\\\"");
        int items = version != null && version.getItems() != null ? version.getItems().size() : 0;
        int number = version != null ? version.getVersionNumber() : 0;
        return "{\"code\":\"" + safeCode + "\",\"status\":\"" + pack.getStatus()
                + "\",\"version\":" + number + ",\"items\":" + items + "}";
    }

    private static String currentActor() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        return auth != null && StringUtils.hasText(auth.getName()) ? auth.getName() : "System";
    }
}
