package com.optimize.elykia.integration;

import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.elykia.inventory.application.ArticleWarehouseReservationBook;
import com.optimize.elykia.inventory.application.FifoStockValuationService;
import com.optimize.elykia.inventory.application.WarehouseStockService;
import com.optimize.elykia.inventory.domain.Articles;
import com.optimize.elykia.inventory.domain.WarehouseReservationStatus;
import com.optimize.elykia.inventory.domain.WarehouseReservationType;
import com.optimize.elykia.inventory.domain.WarehouseStockLedgerEntry;
import com.optimize.elykia.inventory.domain.WarehouseStockPosition;
import com.optimize.elykia.inventory.domain.WarehouseStockReservation;
import com.optimize.elykia.inventory.infrastructure.persistence.ArticlesRepository;
import com.optimize.elykia.inventory.infrastructure.persistence.WarehouseStockLedgerEntryRepository;
import com.optimize.elykia.inventory.infrastructure.persistence.WarehouseStockPositionRepository;
import com.optimize.elykia.inventory.infrastructure.persistence.WarehouseStockReservationRepository;
import com.optimize.elykia.inventory.web.dto.ArticleReservationLineDto;
import com.optimize.elykia.organization.domain.Agency;
import com.optimize.elykia.organization.infrastructure.persistence.AgencyRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.support.TransactionSynchronizationUtils;
import org.springframework.transaction.annotation.Transactional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Invariant de la refonte du stock (plan §10, skill stock-redesign) : après chaque mouvement passé
 * par le moteur, pour chaque agence, stock physique de la position = somme des lots FIFO ouverts de
 * l'agence = solde du grand livre ; la projection {@code Articles.stock_quantity} vaut la somme des
 * positions de toutes les agences.
 */
@SpringBootTest
@ActiveProfiles("test")
@Transactional
class WarehouseStockEngineConsistencyIntegrationTest extends IntegrationTestSupport {

    @Autowired private WarehouseStockService engine;
    @Autowired private FifoStockValuationService fifo;
    @Autowired private ArticlesRepository articlesRepository;
    @Autowired private AgencyRepository agencyRepository;
    @Autowired private WarehouseStockPositionRepository positionRepository;
    @Autowired private WarehouseStockReservationRepository reservationRepository;
    @Autowired private WarehouseStockLedgerEntryRepository ledgerRepository;
    @Autowired private EntityManager entityManager;
    @Autowired private ArticleWarehouseReservationBook reservationBook;

    @Test
    void entryReservationDeliveryAndAdjustment_keepPositionLotsLedgerAndProjectionAligned() {
        Agency lome = agency("LOM-IT", "Lomé IT");
        Agency kara = agency("KAR-IT", "Kara IT");
        Articles article = article("INVARIANT-IT");

        // Entrées dans deux agences
        engine.enterStockWithFifo(lome.getId(), article.getId(), 10, 100.0, "ENTREE", "STOCK_RECEPTION",
                1L, "REC-IT-1", "fournisseur", "Réception", "mag.lome");
        engine.enterStockWithFifo(kara.getId(), article.getId(), 4, 110.0, "ENTREE", "STOCK_RECEPTION",
                2L, "REC-IT-2", "fournisseur", "Réception", "mag.kara");
        assertAgencyConsistent(lome.getId(), article.getId(), 10);
        assertAgencyConsistent(kara.getId(), article.getId(), 4);

        // Réservation de 6 à Lomé, puis livraison de 4 : la réservation consommée est clôturée,
        // seul l'excédent (2) est relâché ; jamais de double relâche.
        WarehouseStockReservation res = engine.reserveStock(lome.getId(), article.getId(),
                WarehouseReservationType.COMMERCIAL_STOCK_REQUEST, 900L, "REQ-IT", "COM-IT", 6, false, "chef");
        assertEquals(6, res.getQuantityReserved());
        engine.releaseStockWithFifo(lome.getId(), article.getId(), 4, 4, "SORTIE", "COMMERCIAL_STOCK_REQUEST",
                900L, "REQ-IT", "COM-IT", "Livraison", "mag.lome");
        engine.fulfillReservations(WarehouseReservationType.COMMERCIAL_STOCK_REQUEST, 900L, article.getId(), 4, "mag.lome");
        flushAndClear();

        WarehouseStockPosition lomePos = position(lome.getId(), article.getId());
        assertEquals(0, lomePos.getReservedQuantity());
        assertEquals(WarehouseReservationStatus.FULFILLED,
                reservationRepository.findById(res.getId()).orElseThrow().getStatus());
        assertAgencyConsistent(lome.getId(), article.getId(), 6);

        // Ajustement négatif à Kara : position, lots et journal bougent ensemble ; pas de stock négatif
        Articles managed = articlesRepository.findById(article.getId()).orElseThrow();
        engine.adjustPositionStock(kara.getId(), managed, -1, null, "ADJUSTMENT", "STOCK_ADJUSTMENT",
                3L, "ADJ-IT", "Casse", "chef");
        assertThrows(CustomValidationException.class, () -> engine.adjustPositionStock(kara.getId(), managed, -50,
                null, "ADJUSTMENT", "STOCK_ADJUSTMENT", 4L, "ADJ-IT-2", "Trop", "chef"));
        assertAgencyConsistent(kara.getId(), article.getId(), 3);

        // Une sortie ne consomme jamais les lots d'une autre agence
        assertThrows(CustomValidationException.class, () -> engine.releaseStockWithFifo(kara.getId(),
                article.getId(), 5, 0, "SORTIE", "STOCK_REQUEST", 5L, "REQ-IT-2", "COM-IT", "Livraison", "mag.kara"));
        assertAgencyConsistent(lome.getId(), article.getId(), 6);

        // Projection Articles = somme des positions des agences
        flushAndClear();
        assertEquals(9, articlesRepository.findById(article.getId()).orElseThrow().getStockQuantity());
    }

    @Test
    void reservationOriginsFollowTheReservedCounter() {
        Agency agency = agency("ORI-IT", "Origines IT");
        Articles article = article("ORIGINES-IT");
        engine.enterStockWithFifo(agency.getId(), article.getId(), 10, 100.0, "ENTREE", "STOCK_RECEPTION",
                11L, "REC-ORI", "fournisseur", "Réception", "mag");

        engine.reserveStock(agency.getId(), article.getId(), WarehouseReservationType.CASH_SALE,
                901L, "CSH-ORI", "Awa Kofi", 2, true, "caissier");
        engine.reserveStock(agency.getId(), article.getId(), WarehouseReservationType.COMMERCIAL_STOCK_REQUEST,
                902L, "REQ-ORI", "COM005", 5, false, "chef");
        assertOrigins(article.getId(), 7, "CSH-ORI:2", "REQ-ORI:5");

        // Livraison : la position baisse avant la clôture de la réservation, les lignes restent justes
        engine.releaseStockWithFifo(agency.getId(), article.getId(), 3, 3, "SORTIE", "STOCK_REQUEST",
                902L, "REQ-ORI", "COM005", "Livraison", "mag");
        engine.fulfillReservations(WarehouseReservationType.COMMERCIAL_STOCK_REQUEST, 902L, article.getId(), 3, "mag");
        assertOrigins(article.getId(), 2, "CSH-ORI:2");

        engine.releaseReservationsForReference(WarehouseReservationType.CASH_SALE, 901L, "caissier");
        assertOrigins(article.getId(), 0);
    }

    /** La transaction de test est annulée : on déclenche le recalcul prévu avant le commit. */
    private void assertOrigins(Long articleId, int reserved, String... expected) {
        TransactionSynchronizationUtils.triggerBeforeCommit(false);
        flushAndClear();
        var view = reservationBook.list(articleId);
        assertEquals(reserved, view.reservedTotal());
        assertEquals(java.util.List.of(expected), view.lines().stream()
                .map(line -> line.reference() + ":" + line.quantity())
                .toList());
        assertEquals(reserved, view.lines().stream().mapToInt(ArticleReservationLineDto::quantity).sum());
    }

    private void assertAgencyConsistent(Long agencyId, Long articleId, int expectedOnHand) {
        flushAndClear();
        WarehouseStockPosition pos = position(agencyId, articleId);
        int ledgerBalance = ledgerRepository.findByAgencyIdAndArticleIdOrderByOccurredAtDescIdDesc(agencyId, articleId)
                .stream()
                .mapToInt(WarehouseStockLedgerEntry::getQuantityDelta)
                .sum();
        assertEquals(expectedOnHand, pos.getOnHandQuantity(), "position");
        assertEquals(expectedOnHand, fifo.getRemainingLotQuantityForAgency(agencyId, articleId), "lots FIFO de l'agence");
        assertEquals(expectedOnHand, ledgerBalance, "solde du grand livre");
    }

    private WarehouseStockPosition position(Long agencyId, Long articleId) {
        return positionRepository.findAll().stream()
                .filter(p -> agencyId.equals(p.getAgencyId()) && articleId.equals(p.getArticleId()))
                .findFirst()
                .orElseThrow();
    }

    private Agency agency(String code, String name) {
        Agency agency = new Agency();
        agency.setCode(code);
        agency.setName(name);
        agency.setActive(true);
        return agencyRepository.saveAndFlush(agency);
    }

    private Articles article(String name) {
        Articles article = new Articles();
        article.setName(name);
        article.setType("PACK");
        article.setMarque("Elykia");
        article.setModel("M-IT");
        article.setPurchasePrice(100.0);
        article.setSellingPrice(150.0);
        article.setCreditSalePrice(180.0);
        return articlesRepository.saveAndFlush(article);
    }

    private void flushAndClear() {
        entityManager.flush();
        entityManager.clear();
    }
}
