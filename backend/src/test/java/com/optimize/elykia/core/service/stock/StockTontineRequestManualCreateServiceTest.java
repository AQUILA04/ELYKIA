package com.optimize.elykia.core.service.stock;

import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.common.securities.security.services.UserService;
import com.optimize.elykia.core.entity.article.Articles;
import com.optimize.elykia.core.entity.stock.StockTontineRequest;
import com.optimize.elykia.core.entity.stock.StockTontineRequestItem;
import com.optimize.elykia.core.enumaration.StockRequestStatus;
import com.optimize.elykia.core.repository.StockTontineRequestRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.ResultSetExtractor;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class StockTontineRequestManualCreateServiceTest {

    @Mock
    private StockTontineRequestService stockTontineRequestService;
    @Mock
    private StockTontineRequestRepository repository;
    @Mock
    private UserService userService;
    @Mock
    private NamedParameterJdbcTemplate jdbc;

    private StockTontineRequestManualCreateService service;

    @BeforeEach
    void setUp() {
        service = new StockTontineRequestManualCreateService(
                stockTontineRequestService, repository, userService, jdbc, null);
        service = new StockTontineRequestManualCreateService(
                stockTontineRequestService, repository, userService, jdbc, service);
    }

    @Test
    void existingClientRequestIdReturnsTheOriginalRequestWithoutSaving() {
        StockTontineRequest incoming = request("COM011", 7L, 3, "aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee");
        StockTontineRequest existing = request("COM011", 7L, 3, "aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee");
        existing.setId(42L);
        existing.setReference("TRQ-2026-12-0000002A");
        when(repository.findByClientRequestIdWithItems("aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee"))
                .thenReturn(Optional.of(existing));

        StockTontineRequest result = service.create(incoming);

        assertEquals(42L, result.getId());
        verify(stockTontineRequestService, never()).save(any());
    }

    @Test
    void identicalRecentManualRequestIsRejectedWithTheExistingReference() {
        StockTontineRequest incoming = request("COM011", 7L, 3, null);
        StockTontineRequest existing = request("COM011", 7L, 3, null);
        existing.setId(8L);
        existing.setReference("TRQ-2026-12-0000006B");
        existing.setStatus(StockRequestStatus.CREATED);
        when(jdbc.query(anyString(), any(MapSqlParameterSource.class), any(ResultSetExtractor.class))).thenReturn(null);
        when(repository.findRecentManualOpenByCollector(eq("COM011"), any(), any(LocalDateTime.class)))
                .thenReturn(List.of(existing));

        CustomValidationException exception = assertThrows(CustomValidationException.class,
                () -> service.createInTransaction(incoming));

        assertEquals("Une demande identique (TRQ-2026-12-0000006B) a déjà été créée récemment.",
                exception.getMessage());
        verify(stockTontineRequestService, never()).save(any());
    }

    @Test
    void differentQuantityIsNotTreatedAsDuplicate() {
        StockTontineRequest incoming = request("COM011", 7L, 4, null);
        StockTontineRequest existing = request("COM011", 7L, 3, null);
        existing.setReference("TRQ-2026-12-0000006B");
        when(jdbc.query(anyString(), any(MapSqlParameterSource.class), any(ResultSetExtractor.class))).thenReturn(null);
        when(repository.findRecentManualOpenByCollector(eq("COM011"), any(), any(LocalDateTime.class)))
                .thenReturn(List.of(existing));
        when(stockTontineRequestService.save(incoming)).thenReturn(incoming);

        assertEquals(incoming, service.createInTransaction(incoming));
        verify(stockTontineRequestService).save(incoming);
    }

    @Test
    void uniqueViolationReloadsTheExistingClientRequestId() {
        StockTontineRequest incoming = request("COM011", 7L, 3, "retry-key");
        StockTontineRequest existing = request("COM011", 7L, 3, "retry-key");
        existing.setId(9L);
        when(repository.findByClientRequestIdWithItems("retry-key"))
                .thenReturn(Optional.empty(), Optional.empty(), Optional.of(existing));
        when(jdbc.query(anyString(), any(MapSqlParameterSource.class), any(ResultSetExtractor.class))).thenReturn(null);
        when(repository.findRecentManualOpenByCollector(eq("COM011"), any(), any(LocalDateTime.class)))
                .thenReturn(List.of());
        when(stockTontineRequestService.save(incoming))
                .thenThrow(new DataIntegrityViolationException("uk_stock_tontine_request_client_request_id"));

        StockTontineRequest result = service.create(incoming);

        assertEquals(9L, result.getId());
    }

    @Test
    void blankClientRequestIdIsNormalizedToNull() {
        assertNull(StockTontineRequestManualCreateService.normalizeClientRequestId("  "));
        assertEquals("abc", StockTontineRequestManualCreateService.normalizeClientRequestId(" abc "));
    }

    @Test
    void oversizedClientRequestIdIsRejected() {
        assertThrows(CustomValidationException.class,
                () -> StockTontineRequestManualCreateService.normalizeClientRequestId("x".repeat(65)));
    }

    private static StockTontineRequest request(String collector, Long articleId, int quantity, String clientRequestId) {
        Articles article = new Articles();
        article.setId(articleId);
        StockTontineRequestItem item = new StockTontineRequestItem();
        item.setArticle(article);
        item.setQuantity(quantity);
        StockTontineRequest request = new StockTontineRequest();
        request.setCollector(collector);
        request.setClientRequestId(clientRequestId);
        request.addItem(item);
        return request;
    }
}
