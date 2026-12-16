package com.optimize.elykia.core.service.store;

import com.optimize.elykia.core.dto.ArticleReservationLineDto;
import com.optimize.elykia.core.dto.ArticleReservationsDto;
import com.optimize.elykia.core.entity.article.ArticleWarehouseReservation;
import com.optimize.elykia.core.entity.article.Articles;
import com.optimize.elykia.core.repository.ArticleWarehouseReservationRepository;
import com.optimize.elykia.core.service.tontine.BusinessCalendar;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;

@Service
@RequiredArgsConstructor
public class ArticleWarehouseReservationBook {

    private final ArticleWarehouseReservationRepository repository;

    public void hold(Articles article, int quantity, WarehouseReservationSource source) {
        if (article == null || article.getId() == null || quantity <= 0) {
            return;
        }
        WarehouseReservationSource origin = source == null ? unattributed() : source;
        ArticleWarehouseReservation row = findOpen(article.getId(), origin).orElseGet(() -> fresh(article, origin));
        row.setQuantity(row.getQuantity() + quantity);
        repository.save(row);
    }

    public void release(Articles article, int quantity, WarehouseReservationSource source) {
        if (article == null || article.getId() == null || quantity <= 0) {
            return;
        }
        int left = quantity;
        if (source != null && source.sourceId() != null) {
            left = reduce(findOpen(article.getId(), source).orElse(null), left);
        }
        if (left > 0) {
            left = reduce(repository.findFirstByArticleIdAndSourceTypeAndQuantityGreaterThan(
                    article.getId(), ArticleWarehouseReservation.UNATTRIBUTED, 0).orElse(null), left);
        }
        if (left > 0) {
            for (ArticleWarehouseReservation row : openRows(article.getId())) {
                left = reduce(row, left);
                if (left <= 0) {
                    break;
                }
            }
        }
    }

    public ArticleReservationsDto list(Articles article) {
        int reserved = article.getReservedQuantity() == null ? 0 : article.getReservedQuantity();
        List<ArticleReservationLineDto> lines = new ArrayList<>();
        for (ArticleWarehouseReservation row : openRows(article.getId())) {
            boolean known = !ArticleWarehouseReservation.UNATTRIBUTED.equals(row.getSourceType());
            lines.add(new ArticleReservationLineDto(
                    row.getId(),
                    row.getQuantity(),
                    row.getSourceType(),
                    label(row.getSourceType()),
                    row.getSourceId(),
                    row.getReference(),
                    row.getCommercial(),
                    blankToNull(row.getClientName()),
                    row.getClientType(),
                    row.getReservedAt(),
                    known));
        }
        return new ArticleReservationsDto(article.getId(), reserved, List.copyOf(lines));
    }

    private List<ArticleWarehouseReservation> openRows(Long articleId) {
        return repository.findByArticleIdAndQuantityGreaterThanOrderByReservedAtAscIdAsc(articleId, 0);
    }

    private java.util.Optional<ArticleWarehouseReservation> findOpen(Long articleId, WarehouseReservationSource source) {
        if (source.sourceId() == null) {
            return repository.findFirstByArticleIdAndSourceTypeAndQuantityGreaterThan(
                    articleId, source.sourceType(), 0);
        }
        return repository.findFirstByArticleIdAndSourceTypeAndSourceIdAndQuantityGreaterThan(
                articleId, source.sourceType(), source.sourceId(), 0);
    }

    private ArticleWarehouseReservation fresh(Articles article, WarehouseReservationSource source) {
        ArticleWarehouseReservation row = new ArticleWarehouseReservation();
        row.setArticle(article);
        row.setQuantity(0);
        row.setSourceType(source.sourceType());
        row.setSourceId(source.sourceId());
        row.setReference(source.reference());
        row.setCommercial(source.commercial());
        row.setClientName(source.clientName());
        row.setClientType(source.clientType());
        row.setReservedAt(LocalDateTime.now(ZoneId.of(BusinessCalendar.DEFAULT_ZONE)));
        return row;
    }

    private static int reduce(ArticleWarehouseReservation row, int left) {
        if (row == null || left <= 0) {
            return left;
        }
        int taken = Math.min(row.getQuantity(), left);
        row.setQuantity(row.getQuantity() - taken);
        return left - taken;
    }

    private static WarehouseReservationSource unattributed() {
        return new WarehouseReservationSource(ArticleWarehouseReservation.UNATTRIBUTED, null, null, null, null, null);
    }

    static String label(String sourceType) {
        if (ArticleWarehouseReservation.CASH_SALE.equals(sourceType)) {
            return "Vente comptant";
        }
        return "Réservation antérieure";
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
