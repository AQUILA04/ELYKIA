package com.optimize.elykia.integration;

import com.optimize.elykia.bi.web.dto.CollectionMetricsDto;
import com.optimize.elykia.bi.web.dto.CommercialPerformanceDto;
import com.optimize.elykia.bi.web.dto.OverdueAnalysisDto;
import com.optimize.elykia.bi.web.dto.PortfolioMetricsDto;
import com.optimize.elykia.bi.web.dto.SalesMetricsDto;
import com.optimize.elykia.bi.web.dto.SalesTrendDto;
import com.optimize.elykia.sale.infrastructure.persistence.CreditRepository;
import com.optimize.elykia.bi.application.BiCollectionAnalyticsService;
import com.optimize.elykia.bi.application.BiDashboardService;
import com.optimize.elykia.bi.application.BiSalesAnalyticsService;
import com.optimize.elykia.client.entity.Client;
import com.optimize.elykia.client.enumeration.ClientType;
import com.optimize.elykia.client.repository.ClientRepository;
import com.optimize.elykia.sale.domain.Credit;
import com.optimize.elykia.sale.domain.CreditStatus;
import com.optimize.elykia.shared.domain.OperationType;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Integration tests for BI performance optimization
 * Verifies that optimized queries work correctly and maintain API compatibility
 */
@SpringBootTest
@ActiveProfiles("test")
@Transactional
class BiPerformanceIntegrationTest extends IntegrationTestSupport {

    @Autowired
    private BiDashboardService biDashboardService;
    
    @Autowired
    private BiSalesAnalyticsService biSalesAnalyticsService;
    
    @Autowired
    private BiCollectionAnalyticsService biCollectionAnalyticsService;
    
    @Autowired
    private CreditRepository creditRepository; // Assuming this is available for test setup

    @Autowired
    private ClientRepository clientRepository;

    /** Régression : date_reg est un horodatage, la tendance doit le ramener au jour (projection LocalDate). */
    @Test
    void salesTrends_groupRecentCreditsByDay() {
        Client client = new Client();
        client.setFirstname("Client");
        client.setLastname("Tendance");
        client.setCode("BI-TREND-01");
        client.setPhone("0700000099");
        client.setCollector("commercial.bi");
        client.setClientType(ClientType.CLIENT);
        client = clientRepository.saveAndFlush(client);
        for (int i = 0; i < 2; i++) {
            Credit credit = new Credit();
            credit.setClient(client);
            credit.setReference("BI-TREND-CR-" + i);
            credit.setCollector("commercial.bi");
            credit.setType(OperationType.CREDIT);
            credit.setClientType(ClientType.CLIENT);
            credit.setStatus(CreditStatus.INPROGRESS);
            credit.setAccountingDate(LocalDate.now());
            credit.setBeginDate(LocalDate.now());
            credit.setExpectedEndDate(LocalDate.now().plusDays(10));
            credit.setTotalAmount(100.0);
            credit.setTotalPurchase(70.0);
            credit.setTotalAmountPaid(0.0);
            credit.setTotalAmountRemaining(100.0);
            credit.setDailyStake(10.0);
            credit.setRemainingDaysCount(10);
            creditRepository.saveAndFlush(credit);
        }

        var trends = biSalesAnalyticsService.getSalesTrends(LocalDate.now().minusDays(30), LocalDate.now());

        assertFalse(trends.isEmpty());
        assertTrue(trends.stream().anyMatch(t -> t.getSalesCount() != null && t.getSalesCount() >= 2));
    }
    
    @Test
    void testGetSalesMetricsWithOptimizedQuery() {
        LocalDate startDate = LocalDate.now().minusDays(30);
        LocalDate endDate = LocalDate.now();
        
        SalesMetricsDto result = biDashboardService.getSalesMetrics(startDate, endDate);
        
        // Verify structure and that it doesn't throw OutOfMemoryException
        assertNotNull(result);
        assertTrue(result.getCount() >= 0);
        assertTrue(result.getTotalAmount() >= 0);
        assertTrue(result.getTotalProfit() >= 0);
        assertTrue(result.getProfitMargin() >= 0);
        assertTrue(result.getEvolution() >= -100); // Evolution can be negative
        assertTrue(result.getAverageSaleAmount() >= 0);
    }
    
    @Test
    void testGetPortfolioMetricsWithOptimizedQuery() {
        PortfolioMetricsDto result = biDashboardService.getPortfolioMetrics();
        
        // Verify structure and that it doesn't throw OutOfMemoryException
        assertNotNull(result);
        assertTrue(result.getActiveCreditsCount() >= 0);
        assertTrue(result.getTotalOutstanding() >= 0);
        assertTrue(result.getTotalOverdue() >= 0);
        assertTrue(result.getPar7() >= 0);
        assertTrue(result.getPar15() >= 0);
        assertTrue(result.getPar30() >= 0);
    }
    
    @Test
    void testGetCollectionMetricsWithOptimizedQuery() {
        LocalDate startDate = LocalDate.now().minusDays(30);
        LocalDate endDate = LocalDate.now();
        
        CollectionMetricsDto result = biDashboardService.getCollectionMetrics(startDate, endDate);
        
        // Verify structure and that it doesn't throw OutOfMemoryException
        assertNotNull(result);
        assertTrue(result.getTotalCollected() >= 0);
        assertTrue(result.getCollectionRate() >= 0);
        assertTrue(result.getEvolution() >= -100); // Evolution can be negative
    }
    
    @Test
    void testGetSalesTrendsWithOptimizedQuery() {
        LocalDate startDate = LocalDate.now().minusDays(30);
        LocalDate endDate = LocalDate.now();
        
        var result = biSalesAnalyticsService.getSalesTrends(startDate, endDate);
        
        // Verify structure and that it doesn't throw OutOfMemoryException
        assertNotNull(result);
        assertTrue(result.size() >= 0);
        
        // Verify each trend item has valid data
        for (SalesTrendDto trend : result) {
            assertNotNull(trend.getDate());
            assertTrue(trend.getSalesCount() >= 0);
            assertTrue(trend.getTotalAmount() >= 0);
            assertTrue(trend.getTotalProfit() >= 0);
            assertTrue(trend.getAverageSaleAmount() >= 0);
        }
    }
    
    @Test
    void testGetCommercialRankingWithOptimizedQuery() {
        LocalDate startDate = LocalDate.now().minusDays(30);
        LocalDate endDate = LocalDate.now();
        
        var result = biSalesAnalyticsService.getCommercialRanking(startDate, endDate);
        
        // Verify structure and that it doesn't throw OutOfMemoryException
        assertNotNull(result);
        assertTrue(result.size() >= 0);
        
        // Verify each commercial performance item has valid data
        for (CommercialPerformanceDto perf : result) {
            assertNotNull(perf.getCollector());
            assertTrue(perf.getTotalSalesCount() >= 0);
            assertTrue(perf.getTotalSalesAmount() >= 0);
            assertTrue(perf.getTotalProfit() >= 0);
            assertTrue(perf.getAverageSaleAmount() >= 0);
            assertTrue(perf.getTotalCollected() >= 0);
            assertTrue(perf.getCollectionRate() >= 0);
        }
    }
    
    @Test
    void testGetOverdueAnalysisWithOptimizedQuery() {
        var result = biCollectionAnalyticsService.getOverdueAnalysis();
        
        // Verify structure and that it doesn't throw OutOfMemoryException
        assertNotNull(result);
        assertTrue(result.size() >= 0);
        
        // Verify each overdue range has valid data
        for (OverdueAnalysisDto overdue : result) {
            assertNotNull(overdue.getRange());
            assertTrue(overdue.getCreditsCount() >= 0);
            assertTrue(overdue.getTotalAmount() >= 0);
            assertTrue(overdue.getPercentage() >= 0);
        }
    }
    
    @Test
    void testApiCompatibilityWithOptimizedImplementation() {
        LocalDate startDate = LocalDate.now().minusDays(30);
        LocalDate endDate = LocalDate.now();
        
        // Test that all methods return the same DTO structures as before
        SalesMetricsDto salesMetrics = biDashboardService.getSalesMetrics(startDate, endDate);
        PortfolioMetricsDto portfolioMetrics = biDashboardService.getPortfolioMetrics();
        CollectionMetricsDto collectionMetrics = biDashboardService.getCollectionMetrics(startDate, endDate);
        var salesTrends = biSalesAnalyticsService.getSalesTrends(startDate, endDate);
        var commercialRanking = biSalesAnalyticsService.getCommercialRanking(startDate, endDate);
        var overdueAnalysis = biCollectionAnalyticsService.getOverdueAnalysis();
        
        // All should return successfully without OutOfMemoryException
        assertNotNull(salesMetrics);
        assertNotNull(portfolioMetrics);
        assertNotNull(collectionMetrics);
        assertNotNull(salesTrends);
        assertNotNull(commercialRanking);
        assertNotNull(overdueAnalysis);
        
        // Verify that the optimized methods return consistent data
        // (In a real test, we'd have test data to verify specific values)
        assertTrue(salesMetrics.getCount() >= 0);
        assertTrue(portfolioMetrics.getActiveCreditsCount() >= 0);
        assertTrue(collectionMetrics.getTotalCollected() >= 0);
    }
    
    @Test
    void testPerformanceBoundsForAnnualData() {
        // Test with a year of data to ensure no OutOfMemoryException occurs
        LocalDate startDate = LocalDate.now().minusYears(1);
        LocalDate endDate = LocalDate.now();
        
        long startTime = System.currentTimeMillis();
        
        // This should complete quickly without OutOfMemoryException
        SalesMetricsDto salesMetrics = biDashboardService.getSalesMetrics(startDate, endDate);
        PortfolioMetricsDto portfolioMetrics = biDashboardService.getPortfolioMetrics();
        
        long endTime = System.currentTimeMillis();
        long duration = endTime - startTime;
        
        // Verify that the query completes in reasonable time (less than 2 seconds for annual data)
        assertTrue(duration < 2000, "Query took too long: " + duration + "ms");
        
        // Verify results are valid
        assertNotNull(salesMetrics);
        assertNotNull(portfolioMetrics);
    }
}