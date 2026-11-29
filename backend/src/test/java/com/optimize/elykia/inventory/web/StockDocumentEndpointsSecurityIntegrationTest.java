package com.optimize.elykia.inventory.web;

import com.optimize.common.securities.security.services.UserDetailsImpl;
import com.optimize.elykia.integration.IntegrationTestSupport;
import com.optimize.elykia.inventory.application.document.StockDocument;
import com.optimize.elykia.inventory.application.document.StockDocumentRenderer;
import com.optimize.elykia.inventory.application.document.StockDocumentService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.util.Arrays;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Les documents du stock reprennent exactement la permission de lecture de leur écran : sécurité de
 * méthode réelle, documents simulés.
 */
@SpringBootTest
@ActiveProfiles("test")
class StockDocumentEndpointsSecurityIntegrationTest extends IntegrationTestSupport {

    @Autowired private StockControlController controlController;
    @Autowired private StockProcurementController procurementController;
    @Autowired private StockReceptionV2Controller receptionController;
    @MockitoBean private StockDocumentService documentService;
    @MockitoBean private StockDocumentRenderer documentRenderer;

    @BeforeEach
    void stubDocuments() {
        StockDocument doc = new StockDocument("DOC-1", "Document", "DOC-1", "Brouillon",
                List.of(), List.of(), List.of(), null, null, List.of(), "29/11/2026 10:00");
        when(documentService.countSheet(anyLong())).thenReturn(doc);
        when(documentService.countReport(anyLong())).thenReturn(doc);
        when(documentService.periodReport(anyLong())).thenReturn(doc);
        when(documentService.purchaseOrder(anyLong())).thenReturn(doc);
        when(documentService.reception(anyLong(), anyBoolean())).thenReturn(doc);
        when(documentRenderer.toPdf(any())).thenReturn(new byte[]{'%', 'P', 'D', 'F'});
        when(documentRenderer.toXlsx(any())).thenReturn(new byte[]{'P', 'K'});
    }

    @AfterEach
    void clearContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void counter_printsBlindSheet_butNotTheReportWithSystemQuantities() {
        authenticate("mag01", "MAGASINIER", "ROLE_COUNT_STOCK");

        ResponseEntity<byte[]> sheet = controlController.countSheetPdf(3L);
        assertThat(sheet.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(sheet.getHeaders().getFirst(HttpHeaders.CONTENT_DISPOSITION)).contains("DOC-1.pdf");

        assertThatThrownBy(() -> controlController.countReportPdf(3L)).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> controlController.countReportXlsx(3L)).isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void approver_downloadsCountReportInPdfAndExcel() {
        authenticate("chef01", "CHEF_MAGASIN", "ROLE_APPROVE_STOCK_COUNT");

        assertThat(controlController.countReportPdf(3L).getHeaders().getContentType().toString()).isEqualTo("application/pdf");
        assertThat(controlController.countReportXlsx(3L).getHeaders().getFirst(HttpHeaders.CONTENT_DISPOSITION)).contains("DOC-1.xlsx");
    }

    @Test
    void closingReport_andPurchaseOrder_requireTheirReadPermission() {
        authenticate("com01", "COMMERCIAL", "ROLE_CREDIT");
        assertThatThrownBy(() -> controlController.periodReportPdf(5L)).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> procurementController.purchaseOrderPdf(1L)).isInstanceOf(AccessDeniedException.class);

        authenticate("ges01", "GESTIONNAIRE", "ROLE_CLOSE_STOCK_PERIOD", "ROLE_PURCHASE_ORDER");
        assertThat(controlController.periodReportXlsx(5L).getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(procurementController.purchaseOrderPdf(1L).getStatusCode()).isEqualTo(HttpStatus.OK);
    }

    @Test
    void receptionSlip_readByStorekeeper_pricesOnlyWithPermission_andValidationReservedToApprover() {
        authenticate("com01", "COMMERCIAL", "ROLE_CREDIT");
        assertThatThrownBy(() -> receptionController.pdf(4L)).isInstanceOf(AccessDeniedException.class);

        authenticate("mag01", "MAGASINIER", "ROLE_STOREKEEPER");
        assertThat(receptionController.pdf(4L).getStatusCode()).isEqualTo(HttpStatus.OK);
        verify(documentService).reception(4L, false);
        assertThatThrownBy(() -> receptionController.validate(4L)).isInstanceOf(AccessDeniedException.class);

        authenticate("chef01", "CHEF_MAGASIN", "ROLE_VALIDATE_RECEPTION", "ROLE_SHOW_PURCHASE_PRICE");
        receptionController.pdf(4L);
        verify(documentService).reception(4L, true);
    }

    private static void authenticate(String username, String profile, String... permissions) {
        List<SimpleGrantedAuthority> authorities = Arrays.stream(permissions).map(SimpleGrantedAuthority::new).toList();
        UserDetailsImpl principal = new UserDetailsImpl(1L, username, username + "@test.local", "x", authorities, profile);
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(principal, null, authorities));
    }
}
