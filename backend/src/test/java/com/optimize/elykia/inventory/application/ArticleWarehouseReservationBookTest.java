package com.optimize.elykia.inventory.application;

import com.optimize.elykia.inventory.domain.ArticleWarehouseReservation;
import com.optimize.elykia.inventory.domain.Articles;
import com.optimize.elykia.inventory.domain.WarehouseReservationType;
import com.optimize.elykia.inventory.domain.WarehouseStockReservation;
import com.optimize.elykia.inventory.infrastructure.persistence.ArticleWarehouseReservationRepository;
import com.optimize.elykia.inventory.infrastructure.persistence.ArticlesRepository;
import com.optimize.elykia.inventory.infrastructure.persistence.WarehouseStockPositionRepository;
import com.optimize.elykia.inventory.infrastructure.persistence.WarehouseStockReservationRepository;
import com.optimize.elykia.inventory.web.dto.ArticleReservationLineDto;
import com.optimize.elykia.inventory.web.dto.ArticleReservationsDto;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class ArticleWarehouseReservationBookTest {

    private static final long ARTICLE = 7L;

    @Mock private ArticleWarehouseReservationRepository repository;
    @Mock private WarehouseStockReservationRepository engineRepository;
    @Mock private WarehouseStockPositionRepository positionRepository;
    @Mock private ArticlesRepository articlesRepository;

    private ArticleWarehouseReservationBook book;
    private final List<ArticleWarehouseReservation> rows = new ArrayList<>();
    private final List<WarehouseStockReservation> engine = new ArrayList<>();
    private int reserved;

    @BeforeEach
    void setUp() {
        book = new ArticleWarehouseReservationBook(repository, engineRepository, positionRepository, articlesRepository);
        when(repository.save(any())).thenAnswer(invocation -> {
            ArticleWarehouseReservation row = invocation.getArgument(0);
            if (row.getId() == null) {
                row.setId((long) rows.size() + 1);
                rows.add(row);
            }
            return row;
        });
        when(repository.findByArticleIdAndQuantityGreaterThanOrderByReservedAtAscIdAsc(ARTICLE, 0))
                .thenAnswer(invocation -> open());
        when(repository.findBySourceTypeAndSourceIdAndQuantityGreaterThan(any(), anyLong(), anyInt()))
                .thenAnswer(invocation -> open().stream()
                        .filter(row -> row.getSourceType().equals(invocation.getArgument(0))
                                && invocation.getArgument(1).equals(row.getSourceId()))
                        .toList());
        when(engineRepository.findByArticleIdAndStatusInOrderByCreatedAtAscIdAsc(eq(ARTICLE), any()))
                .thenAnswer(invocation -> engine.stream()
                        .filter(r -> invocation.<java.util.Collection<?>>getArgument(1).contains(r.getStatus()))
                        .toList());
        when(engineRepository.existsByReservationTypeAndReferenceIdAndArticleId(any(), anyLong(), anyLong()))
                .thenAnswer(invocation -> engine.stream().anyMatch(r ->
                        r.getReservationType() == invocation.getArgument(0)
                                && r.getReferenceId().equals(invocation.getArgument(1))));
        when(positionRepository.sumReservedByArticleId(ARTICLE)).thenAnswer(invocation -> reserved);
    }

    @Test
    void engineReservationsAreListedWithTheirOrigin() {
        engine(WarehouseReservationType.CASH_SALE, 56L, "CSH-9", "Awa Kofi", 1, "caissier");
        engine(WarehouseReservationType.COMMERCIAL_STOCK_REQUEST, 12L, "REQ-12", "COM005", 3, "chef");
        reserved = 4;

        book.sync(ARTICLE);
        book.sync(ARTICLE);

        ArticleReservationsDto view = view();
        assertEquals(2, view.lines().size());
        ArticleReservationLineDto cash = view.lines().get(0);
        assertEquals("Vente comptant", cash.sourceLabel());
        assertEquals("CSH-9", cash.reference());
        assertEquals("Awa Kofi", cash.clientName());
        assertEquals("caissier", cash.commercial());
        assertTrue(cash.attributable());
        ArticleReservationLineDto request = view.lines().get(1);
        assertEquals("Demande de stock commercial", request.sourceLabel());
        assertEquals("COM005", request.commercial());
        assertEquals(3, request.quantity());
    }

    @Test
    void counterWithoutOpenOperationIsAPreviousReservation() {
        reserved = 5;

        book.sync(ARTICLE);

        ArticleReservationLineDto line = view().lines().get(0);
        assertEquals("Réservation antérieure", line.sourceLabel());
        assertEquals(5, line.quantity());
        assertFalse(line.attributable());
    }

    @Test
    void releasedReservationDisappearsAndShortageHoldsNothing() {
        WarehouseStockReservation sale = engine(WarehouseReservationType.CASH_SALE, 56L, "CSH-9", "Awa", 2, "c");
        engine(WarehouseReservationType.COMMERCIAL_STOCK_REQUEST, 12L, "REQ-12", "COM005", 0, "chef");
        reserved = 2;
        book.sync(ARTICLE);
        assertEquals(1, view().lines().size());

        sale.markReleased();
        reserved = 0;
        book.sync(ARTICLE);

        assertTrue(view().lines().isEmpty());
    }

    @Test
    void legacySaleFromV060IsKeptAndTheUnknownRemainderShrinksFirst() {
        ArticleWarehouseReservation legacy = legacy(90L, 2);
        engine(WarehouseReservationType.TRANSFER, 3L, "TRF-3", "AGENCE-2", 4, "chef");
        reserved = 7;
        book.sync(ARTICLE);
        assertEquals(2, legacy.getQuantity());
        assertEquals(List.of(2, 4, 1), view().lines().stream().map(ArticleReservationLineDto::quantity).toList());

        reserved = 6;
        book.sync(ARTICLE);

        assertEquals(2, legacy.getQuantity());
        assertEquals(6, view().lines().stream().mapToInt(ArticleReservationLineDto::quantity).sum());
    }

    @Test
    void deliveringALegacySaleLeavesItsQuantityUnattributed() {
        ArticleWarehouseReservation legacy = legacy(90L, 2);
        reserved = 2;

        book.closeUntracked(WarehouseReservationType.CASH_SALE, 90L, ARTICLE);

        assertEquals(0, legacy.getQuantity());
        ArticleReservationLineDto line = view().lines().get(0);
        assertEquals(ArticleWarehouseReservation.UNATTRIBUTED, line.sourceType());
        assertEquals(2, line.quantity());
    }

    private ArticleReservationsDto view() {
        Articles article = new Articles();
        article.setId(ARTICLE);
        article.setReservedQuantity(reserved);
        when(articlesRepository.findById(ARTICLE)).thenReturn(Optional.of(article));
        return book.list(ARTICLE);
    }

    private List<ArticleWarehouseReservation> open() {
        return rows.stream().filter(row -> row.getQuantity() > 0).toList();
    }

    private WarehouseStockReservation engine(WarehouseReservationType type, long referenceId, String code,
                                             String beneficiary, int quantity, String actor) {
        WarehouseStockReservation reservation = WarehouseStockReservation.create(
                1L, ARTICLE, type, referenceId, code, beneficiary, Math.max(quantity, 1), quantity, actor);
        engine.add(reservation);
        return reservation;
    }

    private ArticleWarehouseReservation legacy(long saleId, int quantity) {
        ArticleWarehouseReservation row = new ArticleWarehouseReservation();
        row.setArticleId(ARTICLE);
        row.setSourceType(WarehouseReservationType.CASH_SALE.name());
        row.setSourceId(saleId);
        row.setReference("CSH-ANCIEN");
        row.setQuantity(quantity);
        return repository.save(row);
    }
}
