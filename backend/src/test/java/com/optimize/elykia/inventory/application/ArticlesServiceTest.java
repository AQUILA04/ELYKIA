package com.optimize.elykia.inventory.application;

import com.optimize.common.securities.models.User;
import com.optimize.common.securities.security.services.UserService;
import com.optimize.elykia.inventory.web.dto.ArticlesDto;
import com.optimize.elykia.inventory.web.dto.StockEntry;
import com.optimize.elykia.inventory.web.dto.StockEntryDto;
import com.optimize.elykia.inventory.domain.ArticleHistory;
import com.optimize.elykia.inventory.domain.Articles;
import com.optimize.elykia.inventory.domain.ArticleStockLotMovementType;
import com.optimize.elykia.inventory.domain.StockReception;
import com.optimize.elykia.inventory.domain.WarehouseStockPosition;
import com.optimize.elykia.inventory.web.mapper.ArticlesMapper;
import com.optimize.elykia.inventory.infrastructure.persistence.ArticlePriceHistoryRepository;
import com.optimize.elykia.inventory.infrastructure.persistence.ArticleStateHistoryRepository;
import com.optimize.elykia.inventory.infrastructure.persistence.ArticlesRepository;
import com.optimize.elykia.inventory.infrastructure.persistence.StockReceptionRepository;
import com.optimize.elykia.inventory.web.dto.PackagingEntryResolution;
import com.optimize.elykia.inventory.domain.ArticlePackagingType;
import com.optimize.elykia.inventory.domain.StockEntryPackagingMode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ArticlesServiceTest {

    @Mock private ArticlesRepository articlesRepository;
    @Mock private ArticlesMapper articlesMapper;
    @Mock private UserService userService;
    @Mock private ArticleHistoryService articleHistoryService;
    @Mock private StockReceptionRepository stockReceptionRepository;
    @Mock private ArticleStateHistoryRepository articleStateHistoryRepository;
    @Mock private ArticlePriceHistoryRepository articlePriceHistoryRepository;
    @Mock private StockValuationFacade stockValuationFacade;
    @Mock private ArticlePackagingPricingService articlePackagingPricingService;
    @Mock private com.optimize.elykia.inventory.infrastructure.persistence.ArticleSalePackRepository articleSalePackRepository;
    @Mock private com.optimize.common.securities.service.ParameterService parameterService;
    @Mock private org.springframework.context.ApplicationEventPublisher eventPublisher;

    @InjectMocks
    private ArticlesService articlesService;

    private Articles article;
    private User currentUser;

    @BeforeEach
    void setUp() {
        // Mock User instead of using constructor to avoid signature mismatches
        currentUser = mock(User.class);
        lenient().when(currentUser.getUsername()).thenReturn("testuser");
        
        article = new Articles();
        article.setId(1L);
        article.setName("Article 1");
        article.setType("Type");
        article.setMarque("Marque");
        article.setModel("Model");
        article.setPurchasePrice(100.0);
        article.setStockQuantity(10);

        lenient().when(stockValuationFacade.resolveEntryUnitPrice(any(), any())).thenAnswer(invocation -> {
            Articles target = invocation.getArgument(0);
            Double requested = invocation.getArgument(1);
            return requested != null && requested > 0 ? requested : target.getPurchasePrice();
        });
        lenient().when(stockValuationFacade.isFifoEnabled()).thenReturn(false);
        lenient().doNothing().when(articlePackagingPricingService).validateArticlePackaging(any());
    }

    @Test
    void createArticles_ShouldGenerateCodeBeforePersist() {
        ArticlesDto dto = new ArticlesDto();
        dto.setType("TOMATE");
        dto.setMarque("SUPER8");
        dto.setModel("70G PETIT");
        dto.setName("SUPER 8");
        dto.setPurchasePrice(96.0);
        dto.setSellingPrice(125.0);
        dto.setCreditSalePrice(150.0);

        Articles mapped = new Articles();
        mapped.setType(dto.getType());
        mapped.setMarque(dto.getMarque());
        mapped.setModel(dto.getModel());
        mapped.setName(dto.getName());
        mapped.setPurchasePrice(dto.getPurchasePrice());
        mapped.setSellingPrice(dto.getSellingPrice());
        mapped.setCreditSalePrice(dto.getCreditSalePrice());

        when(articlesMapper.toEntity(dto)).thenReturn(mapped);
        when(articlesRepository.save(any(Articles.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Articles result = articlesService.createArticles(dto);

        assertThat(result.getCode()).isEqualTo("TOMSU70S8150");
        verify(articlesRepository).save(result);
    }

    @Test
    void makeStockEntries_ShouldCreatePendingReception_WithoutStockImpact() {
        when(userService.getCurrentUser()).thenReturn(currentUser);
        when(articlesRepository.findById(1L)).thenReturn(Optional.of(article));

        StockEntryDto stockEntryDto = new StockEntryDto();
        StockEntry entry = new StockEntry();
        entry.setArticleId(1L);
        entry.setQuantity(5);
        entry.setUnitPrice(120.0);
        stockEntryDto.setArticleEntries(Set.of(entry));

        String result = articlesService.makeStockEntries(stockEntryDto);

        assertThat(result).isEqualTo("success:true");

        verify(articlesRepository, never()).saveAndFlush(any(Articles.class));
        verify(articleHistoryService, never()).create(any(ArticleHistory.class));
        verify(stockValuationFacade, never()).registerEntry(any(), anyInt(), anyDouble(), any(), any(), any());
        verify(stockReceptionRepository, times(1)).save(argThat(reception ->
                reception.getStatus() == com.optimize.elykia.inventory.domain.ReceptionStatus.PENDING));
    }

    @Test
    void makeStockEntries_ShouldNotCreateExpense_WhenQuantityIsZero() {
        when(userService.getCurrentUser()).thenReturn(currentUser);
        when(articlesRepository.findById(1L)).thenReturn(Optional.of(article));

        StockEntryDto stockEntryDto = new StockEntryDto();
        StockEntry entry = new StockEntry();
        entry.setArticleId(1L);
        entry.setQuantity(0);
        entry.setUnitPrice(100.0);
        stockEntryDto.setArticleEntries(Set.of(entry));

        articlesService.makeStockEntries(stockEntryDto);

        verify(stockReceptionRepository, times(1)).save(any(StockReception.class));
        verify(articleHistoryService, never()).create(any(ArticleHistory.class));
        verify(articlePackagingPricingService, never()).resolveFifoEntry(any(), any());
    }

    @Test
    void makeStockEntries_FifoWholesale_PersistsPackagingSnapshot() {
        when(stockValuationFacade.isFifoEnabled()).thenReturn(true);
        when(userService.getCurrentUser()).thenReturn(currentUser);
        article.setPackagingType(ArticlePackagingType.CARTON);
        article.setUnitsPerPackage(24);
        when(articlesRepository.findById(1L)).thenReturn(Optional.of(article));
        when(articlePackagingPricingService.resolveFifoEntry(any(), any())).thenReturn(
                new PackagingEntryResolution(
                        72,
                        208.33,
                        15000.0,
                        StockEntryPackagingMode.WHOLESALE,
                        3,
                        5000.0,
                        ArticlePackagingType.CARTON,
                        24
                )
        );

        StockEntryDto stockEntryDto = new StockEntryDto();
        StockEntry entry = new StockEntry();
        entry.setArticleId(1L);
        entry.setEntryPackagingMode(StockEntryPackagingMode.WHOLESALE);
        entry.setPackageCount(3);
        entry.setPackagePrice(5000.0);
        stockEntryDto.setArticleEntries(Set.of(entry));

        articlesService.makeStockEntries(stockEntryDto);

        verify(stockReceptionRepository).save(argThat(reception -> {
            var item = reception.getItems().iterator().next();
            return item.getQuantity() == 72
                    && item.getUnitPrice() == 208.33
                    && item.getTotalPrice() == 15000.0
                    && item.getEntryPackagingMode() == StockEntryPackagingMode.WHOLESALE
                    && item.getPackageCount() == 3
                    && item.getPackagingTypeSnapshot() == ArticlePackagingType.CARTON
                    && item.getUnitsPerPackageSnapshot() == 24;
        }));
    }

    @Test
    void resetStockForArticle_zeroesEachAgencyPositionThroughTheEngine() {
        WarehouseStockService engine = mock(WarehouseStockService.class);
        articlesService.setWarehouseStockService(engine);
        when(userService.getCurrentUser()).thenReturn(currentUser);
        when(articlesRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(article));
        WarehouseStockPosition lome = WarehouseStockPosition.open(1L, 1L);
        lome.setOnHandQuantity(7);
        WarehouseStockPosition kara = WarehouseStockPosition.open(2L, 1L);
        kara.setOnHandQuantity(3);
        when(engine.getPositionsInScope(1L)).thenReturn(java.util.List.of(lome, kara));

        articlesService.resetStockForArticle(1L);

        verify(engine).adjustPositionStock(eq(1L), eq(article), eq(-7), isNull(), eq("RESET"), eq("RESET"),
                eq(1L), anyString(), anyString(), eq("testuser"));
        verify(engine).adjustPositionStock(eq(2L), eq(article), eq(-3), isNull(), eq("RESET"), eq("RESET"),
                eq(1L), anyString(), anyString(), eq("testuser"));
        // Plus aucune écriture directe des compteurs Articles
        verify(articlesRepository, never()).saveAndFlush(any(Articles.class));
    }

    @Test
    void resetStockForArticle_refusesWhileQuantitiesAreReserved() {
        WarehouseStockService engine = mock(WarehouseStockService.class);
        articlesService.setWarehouseStockService(engine);
        when(articlesRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(article));
        WarehouseStockPosition pos = WarehouseStockPosition.open(1L, 1L);
        pos.setOnHandQuantity(5);
        pos.setReservedQuantity(2);
        when(engine.getPositionsInScope(1L)).thenReturn(java.util.List.of(pos));

        org.junit.jupiter.api.Assertions.assertThrows(
                com.optimize.common.entities.exception.CustomValidationException.class,
                () -> articlesService.resetStockForArticle(1L));
        verify(engine, never()).adjustPositionStock(any(), any(), anyInt(), any(), any(), any(), any(), any(), any(), any());
    }

    @Test
    void searchByLabel_normalizesCommercialNamePunctuation() {
        when(articlesRepository.searchByLabel(eq("SARDINE SIL"), any())).thenReturn(java.util.List.of(article));

        assertThat(articlesService.searchByLabel("SARDINE: SIL")).containsExactly(article);
        verify(articlesRepository).searchByLabel(eq("SARDINE SIL"), any());
    }
}
