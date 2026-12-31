package com.optimize.elykia.tontine.application;

import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.common.entities.exception.ResourceNotFoundException;
import com.optimize.elykia.tontine.domain.*;
import com.optimize.elykia.tontine.infrastructure.persistence.TontineMemberPackChoiceRepository;
import com.optimize.elykia.tontine.infrastructure.persistence.TontineMemberPackRepository;
import com.optimize.elykia.tontine.infrastructure.persistence.TontinePackRepository;
import com.optimize.elykia.tontine.web.dto.TontinePackDtos;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Choix d'articles des packs suivis. Sans choix, l'article par défaut du poste est retenu et écrit :
 * l'affichage, la commande et les besoins lisent toujours une valeur.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class TontinePackChoiceService {

    private final TontineMemberPackChoiceRepository choiceRepository;
    private final TontineMemberPackRepository memberPackRepository;
    private final TontinePackRepository packRepository;
    private final Clock clock;

    /** Refuse un choix qui vise un pack que l'adhésion ne prend pas. */
    public void assertChoicesTargetPacks(Collection<Long> packIds, List<TontinePackDtos.PackChoiceRequest> requested) {
        for (TontinePackDtos.PackChoiceRequest choice : nullSafe(requested)) {
            if (choice.packId() == null || !packIds.contains(choice.packId())) {
                throw new CustomValidationException("Un choix d'article vise un pack qui n'est pas suivi.");
            }
        }
    }

    /**
     * Choix d'un pack, par poste. Un choix sans {@code packId} est lu comme visant ce pack.
     * Un poste d'un autre pack, un article hors liste ou deux choix sur un poste sont refusés.
     */
    public Map<Long, Long> validate(TontinePack pack, List<TontinePackDtos.PackChoiceRequest> requested) {
        Map<Long, TontinePackItem> items = pack.getItems().stream()
                .collect(Collectors.toMap(TontinePackItem::getId, item -> item));
        Map<Long, Long> chosen = new LinkedHashMap<>();
        for (TontinePackDtos.PackChoiceRequest choice : nullSafe(requested)) {
            if (choice.packId() != null && !choice.packId().equals(pack.getId())) {
                continue;
            }
            TontinePackItem item = items.get(choice.packItemId());
            if (item == null) {
                throw new CustomValidationException(
                        "Un choix vise un poste qui n'appartient pas au pack « " + pack.getName() + " ».");
            }
            if (choice.articleId() == null || !allowedArticles(item).containsKey(choice.articleId())) {
                throw new CustomValidationException("L'article demandé n'est pas proposé pour le poste « "
                        + item.getSlotLabel() + " » du pack « " + pack.getName() + " ».");
            }
            if (chosen.put(item.getId(), choice.articleId()) != null) {
                throw new CustomValidationException(
                        "Le poste « " + item.getSlotLabel() + " » reçoit deux choix.");
            }
        }
        return chosen;
    }

    /** Écrit une ligne par poste au rattachement d'un pack, défaut compris. */
    @Transactional
    public void writeChoices(TontineMemberPack link, TontinePack pack,
                             List<TontinePackDtos.PackChoiceRequest> requested) {
        Map<Long, Long> chosen = validate(pack, requested);
        List<TontineMemberPackChoice> rows = new ArrayList<>();
        for (TontinePackItem item : pack.getItems()) {
            Long articleId = chosen.getOrDefault(item.getId(), item.getDefaultArticleId());
            rows.add(row(new TontineMemberPackChoice(), link, item, articleId, chosen.containsKey(item.getId())));
        }
        choiceRepository.saveAll(rows);
    }

    /**
     * Modifie les choix d'un pack suivi tant qu'aucune commande n'existe. Les postes non cités gardent
     * leur choix.
     */
    @Transactional
    public List<TontinePackDtos.PackSlotView> updateChoices(
            TontineMember member, Long packId, List<TontinePackDtos.PackChoiceRequest> requested) {
        if (!isEditable(member)) {
            throw new CustomValidationException(
                    "La commande de ce membre existe déjà : les choix d'articles ne changent plus. "
                            + "En cas de rupture, passez par la substitution.");
        }
        TontineMemberPack link = memberPackRepository.findByTontineMemberIdAndEndedAtIsNullOrderById(member.getId())
                .stream()
                .filter(l -> l.getPackId().equals(packId))
                .findFirst()
                .orElseThrow(() -> new CustomValidationException("Ce membre ne suit pas ce pack."));
        for (TontinePackDtos.PackChoiceRequest choice : nullSafe(requested)) {
            if (choice.packId() != null && !choice.packId().equals(packId)) {
                throw new CustomValidationException("Un choix d'article vise un autre pack.");
            }
        }
        TontinePack pack = requirePack(packId);
        Map<Long, Long> chosen = validate(pack, requested);
        Map<Long, TontineMemberPackChoice> existing = choiceRepository.findByTontineMemberPackId(link.getId())
                .stream()
                .collect(Collectors.toMap(TontineMemberPackChoice::getTontinePackItemId, c -> c));
        List<TontineMemberPackChoice> rows = new ArrayList<>();
        for (TontinePackItem item : pack.getItems()) {
            TontineMemberPackChoice current = existing.get(item.getId());
            if (chosen.containsKey(item.getId())) {
                rows.add(row(current != null ? current : new TontineMemberPackChoice(),
                        link, item, chosen.get(item.getId()), true));
            } else if (current == null) {
                rows.add(row(new TontineMemberPackChoice(), link, item, item.getDefaultArticleId(), false));
            }
        }
        choiceRepository.saveAll(rows);
        return slots(link, pack);
    }

    /** Les choix restent modifiables tant qu'aucune commande ni clôture n'existe. */
    public boolean isEditable(TontineMember member) {
        return member.getDelivery() == null
                && member.getDeliveryStatus() != TontineMemberDeliveryStatus.DELIVERED
                && member.getDeliveryStatus() != TontineMemberDeliveryStatus.SETTLED_NO_DELIVERY;
    }

    /** Composition effective d'un pack suivi. */
    public List<TontinePackDtos.PackSlotView> slots(TontineMemberPack link, TontinePack pack) {
        Map<Long, TontineMemberPackChoice> chosen = choiceRepository.findByTontineMemberPackId(link.getId())
                .stream()
                .collect(Collectors.toMap(TontineMemberPackChoice::getTontinePackItemId, c -> c));
        return pack.getItems().stream()
                .map(item -> {
                    TontineMemberPackChoice choice = chosen.get(item.getId());
                    Long articleId = choice != null ? choice.getChosenArticleId() : item.getDefaultArticleId();
                    String articleName = choice != null ? choice.getChosenArticleName() : item.getArticleName();
                    return slot(item, articleId, articleName, choice != null && choice.isCustomized());
                })
                .toList();
    }

    /** Résumé d'une demande d'adhésion : les choix demandés, défauts compris. */
    public List<TontinePackDtos.PackSlotView> previewSlots(TontinePack pack, Map<Long, Long> chosen) {
        return pack.getItems().stream()
                .map(item -> {
                    Long articleId = chosen.getOrDefault(item.getId(), item.getDefaultArticleId());
                    return slot(item, articleId,
                            allowedArticles(item).getOrDefault(articleId, item.getArticleName()),
                            chosen.containsKey(item.getId()));
                })
                .toList();
    }

    /** Ligne de choix d'un pack suivi, par poste. */
    public Map<Long, TontineMemberPackChoice> choicesByItem(Collection<Long> memberPackIds) {
        if (memberPackIds.isEmpty()) {
            return Map.of();
        }
        return choiceRepository.findByTontineMemberPackIdIn(memberPackIds).stream()
                .collect(Collectors.toMap(TontineMemberPackChoice::getTontinePackItemId, c -> c, (a, b) -> b));
    }

    /** Un même poste est suivi par plusieurs membres : la clé porte aussi le pack suivi. */
    public record ChoiceKey(Long memberPackId, Long packItemId) {
    }

    public Map<ChoiceKey, TontineMemberPackChoice> choicesByPackAndItem(Collection<Long> memberPackIds) {
        if (memberPackIds.isEmpty()) {
            return Map.of();
        }
        return choiceRepository.findByTontineMemberPackIdIn(memberPackIds).stream()
                .collect(Collectors.toMap(c -> new ChoiceKey(c.getTontineMemberPackId(), c.getTontinePackItemId()),
                        c -> c, (a, b) -> b));
    }

    private static TontinePackDtos.PackSlotView slot(TontinePackItem item, Long articleId, String articleName,
                                                     boolean customized) {
        return new TontinePackDtos.PackSlotView(
                item.getId(),
                item.getSlotLabel(),
                item.getQuantity(),
                articleId,
                articleName,
                item.getDefaultArticleId(),
                item.getArticleName(),
                customized,
                item.isCustomizable(),
                item.getVariants().stream()
                        .map(v -> new TontinePackDtos.PackVariantView(
                                v.getArticleId(), v.getArticleName(), v.getSortOrder()))
                        .toList());
    }

    private static Map<Long, String> allowedArticles(TontinePackItem item) {
        Map<Long, String> allowed = new LinkedHashMap<>();
        allowed.put(item.getDefaultArticleId(), item.getArticleName());
        item.getVariants().forEach(v -> allowed.put(v.getArticleId(), v.getArticleName()));
        return allowed;
    }

    private TontineMemberPackChoice row(TontineMemberPackChoice row, TontineMemberPack link, TontinePackItem item,
                                        Long articleId, boolean customized) {
        row.setTontineMemberPackId(link.getId());
        row.setTontinePackItemId(item.getId());
        row.setChosenArticleId(articleId);
        row.setChosenArticleName(allowedArticles(item).get(articleId));
        row.setCustomized(customized);
        row.setChosenAt(LocalDateTime.now(clock));
        row.setChosenBy(currentActor());
        return row;
    }

    private TontinePack requirePack(Long packId) {
        return packRepository.findById(packId)
                .orElseThrow(() -> new ResourceNotFoundException("Pack tontine introuvable : " + packId));
    }

    private static List<TontinePackDtos.PackChoiceRequest> nullSafe(List<TontinePackDtos.PackChoiceRequest> list) {
        return list == null ? List.of() : list.stream().filter(Objects::nonNull).toList();
    }

    private static String currentActor() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        return auth != null && StringUtils.hasText(auth.getName()) ? auth.getName() : "System";
    }
}
