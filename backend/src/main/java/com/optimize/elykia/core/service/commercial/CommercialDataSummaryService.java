package com.optimize.elykia.core.service.commercial;

import com.optimize.elykia.core.dto.CommercialDataSummaryDto;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * Service pour générer le résumé des données d'un commercial
 * Utilisé pour vérifier la complétude de l'initialisation mobile
 */
@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
@Slf4j
public class CommercialDataSummaryService {

    @PersistenceContext
    private EntityManager entityManager;

    /**
     * Génère un résumé complet des données d'un commercial
     * @param commercialUsername Username du commercial
     * @return DTO contenant tous les totaux
     */
    public CommercialDataSummaryDto generateSummary(String commercialUsername) {
        log.info("Generating data summary for commercial: {}", commercialUsername);
        
        CommercialDataSummaryDto summary = new CommercialDataSummaryDto();
        summary.setCommercialUsername(commercialUsername);
        summary.setGeneratedAt(LocalDateTime.now());
        
        LocalDateTime thirtyDaysAgo = LocalDateTime.now().minusDays(30);
        
        try {
            // Clients - Compter les clients du commercial
            Long totalClients = ((Number) entityManager.createNativeQuery(
                "SELECT COUNT(*) FROM client WHERE collector = :collector AND visibility = 'ENABLED' AND client_type = 'CLIENT'")
                .setParameter("collector", commercialUsername)
                .getSingleResult()).longValue();
            summary.setTotalClients(totalClients);
            
            // Distributions (crédits actifs) - Compter les crédits en cours
            Long totalDistributions = ((Number) entityManager.createNativeQuery(
                "SELECT COUNT(*) FROM credit WHERE collector = :collector AND status = 'INPROGRESS' AND visibility = 'ENABLED'")
                .setParameter("collector", commercialUsername)
                .getSingleResult()).longValue();
            summary.setTotalDistributions(totalDistributions);
            
            // Recouvrements des 30 derniers jours
            Long totalRecoveries = ((Number) entityManager.createNativeQuery(
                "SELECT COUNT(*) FROM credit_timeline WHERE collector = :collector " +
                "AND date_reg >= :dateFrom AND date_reg <= :dateTo AND visibility = 'ENABLED'")
                .setParameter("collector", commercialUsername)
                .setParameter("dateFrom", thirtyDaysAgo)
                .setParameter("dateTo", LocalDateTime.now())
                .getSingleResult()).longValue();
            summary.setTotalRecoveries(totalRecoveries);
            
            // Membres de tontine
            Long totalTontineMembers = ((Number) entityManager.createNativeQuery(
                "SELECT COUNT(*) FROM tontine_member tm join client c on tm.client_id = c.id  WHERE c.tontine_collector = :collector AND tm.visibility = 'ENABLED'")
                .setParameter("collector", commercialUsername)
                .getSingleResult()).longValue();
            summary.setTotalTontineMembers(totalTontineMembers);
            
            // Collectes de tontine des 30 derniers jours
            Long totalTontineCollections = ((Number) entityManager.createNativeQuery(
                "SELECT COUNT(*) FROM tontine_collection WHERE commercial_username  = :collector " +
                "AND date_reg >= :dateFrom AND date_reg <= :dateTo AND visibility = 'ENABLED'")
                .setParameter("collector", commercialUsername)
                .setParameter("dateFrom", thirtyDaysAgo)
                .setParameter("dateTo", LocalDateTime.now())
                .getSingleResult()).longValue();
            summary.setTotalTontineCollections(totalTontineCollections);
            
            // Livraisons de tontine des 30 derniers jours
            Long totalTontineDeliveries = ((Number) entityManager.createNativeQuery(
                "SELECT COUNT(*) FROM tontine_delivery WHERE commercial_username = :collector " +
                "AND date_reg >= :dateFrom AND date_reg <= :dateTo AND visibility = 'ENABLED'")
                .setParameter("collector", commercialUsername)
                .setParameter("dateFrom", thirtyDaysAgo)
                .setParameter("dateTo", LocalDateTime.now())
                .getSingleResult()).longValue();
            summary.setTotalTontineDeliveries(totalTontineDeliveries);
            
            // Articles (tous les articles disponibles)
            Long totalArticles = ((Number) entityManager.createNativeQuery(
                "SELECT COUNT(*) FROM articles WHERE visibility IN ('ENABLED', 'DISABLED')")
                .getSingleResult()).longValue();
            summary.setTotalArticles(totalArticles);
            
            // Localités (toutes les localités)
            Long totalLocalities = ((Number) entityManager.createNativeQuery(
                "SELECT COUNT(*) FROM locality WHERE visibility = 'ENABLED'")
                .getSingleResult()).longValue();
            summary.setTotalLocalities(totalLocalities);
            
            // StockOutputs et Accounts - À implémenter selon la structure
            summary.setTotalStockOutputs(0L);
            summary.setTotalAccounts(0L);
            
            // Stock Tontine - Nombre d'items (lignes)
            Long totalTontineStockItems = ((Number) entityManager.createNativeQuery(
                "SELECT COUNT(*) FROM tontine_stock WHERE commercial = :collector AND available_quantity > 0 AND year = :year")
                .setParameter("year", LocalDate.now().getYear())
                .setParameter("collector", commercialUsername)
                .getSingleResult()).longValue();
            summary.setTotalTontineStockItems(totalTontineStockItems);
            
            // Stock Tontine - Somme des quantités disponibles
            Long totalTontineStockAvailable = ((Number) entityManager.createNativeQuery(
                "SELECT COALESCE(SUM(available_quantity), 0) FROM tontine_stock WHERE commercial = :collector AND available_quantity > 0 AND year = :year")
                .setParameter("year", LocalDate.now().getYear())
                .setParameter("collector", commercialUsername)
                .getSingleResult()).longValue();
            summary.setTotalTontineStockAvailable(totalTontineStockAvailable);
            LocalDate today = LocalDate.now();
            
            // Stock Commercial - Nombre d'items (lignes)
            Long totalCommercialStockItems = ((Number) entityManager.createNativeQuery(
                "SELECT COUNT(*) " +
                "FROM commercial_monthly_stock_item cms_item " +
                "JOIN commercial_monthly_stock cms ON cms_item.monthly_stock_id = cms.id " +
                "WHERE cms.collector = :collector AND cms_item.quantity_remaining > 0 AND cms.month = "+ today.getMonthValue() +" AND cms.year = " + today.getYear())
                .setParameter("collector", commercialUsername)
                .getSingleResult()).longValue();
            summary.setTotalCommercialStockItems(totalCommercialStockItems);
            
            // Stock Commercial - Somme des quantités restantes
            Long totalCommercialStockRemaining = ((Number) entityManager.createNativeQuery(
                "SELECT COALESCE(SUM(cms_item.quantity_remaining), 0) " +
                "FROM commercial_monthly_stock_item cms_item " +
                "JOIN commercial_monthly_stock cms ON cms_item.monthly_stock_id = cms.id " +
                "WHERE cms.collector = :collector AND cms_item.quantity_remaining > 0 AND cms.month = "+ today.getMonthValue() +" AND cms.year = " + today.getYear())
                .setParameter("collector", commercialUsername)
                .getSingleResult()).longValue();
            summary.setTotalCommercialStockRemaining(totalCommercialStockRemaining);
            
            log.info("Summary generated for {}: {} clients, {} distributions, {} recoveries, {} tontine members, {} tontine stock items ({} qty), {} commercial stock items ({} qty)", 
                commercialUsername,
                summary.getTotalClients(), 
                summary.getTotalDistributions(), 
                summary.getTotalRecoveries(),
                summary.getTotalTontineMembers(),
                summary.getTotalTontineStockItems(),
                summary.getTotalTontineStockAvailable(),
                summary.getTotalCommercialStockItems(),
                summary.getTotalCommercialStockRemaining()
            );
            
        } catch (Exception e) {
            log.error("Error generating summary for commercial {}: {}", commercialUsername, e.getMessage());
            throw new RuntimeException("Failed to generate data summary", e);
        }
        
        return summary;
    }
}
