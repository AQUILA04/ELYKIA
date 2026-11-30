package com.optimize.elykia.sale.web;

import com.optimize.elykia.sale.application.PosCashSaleService;
import com.optimize.elykia.sale.web.dto.PosArticleView;
import com.optimize.elykia.sale.web.dto.PosCashSaleRequest;
import com.optimize.elykia.sale.web.dto.PosCashSaleResponse;
import com.optimize.elykia.sale.web.dto.SaleReceiptView;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v2/cash-sales")
@CrossOrigin
public class PosCashSaleController {

    private final PosCashSaleService service;

    public PosCashSaleController(PosCashSaleService service) {
        this.service = service;
    }

    @GetMapping("/articles")
    public ResponseEntity<List<PosArticleView>> articles(@RequestParam(defaultValue = "") String q) {
        return ResponseEntity.ok(service.searchArticles(q));
    }

    @PostMapping
    public ResponseEntity<PosCashSaleResponse> sell(@RequestBody PosCashSaleRequest request) {
        return ResponseEntity.ok(service.sell(request));
    }

    /** Ventes caisse payées que le magasin doit remettre (agence courante). */
    @GetMapping("/deliveries")
    public ResponseEntity<com.optimize.elykia.shared.web.PageResponse<com.optimize.elykia.sale.web.dto.PosDeliveryView>> deliveries(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(com.optimize.elykia.shared.web.PageResponse.of(service.pendingDeliveries(
                org.springframework.data.domain.PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 100)))));
    }

    /** Remise magasin : sortie FIFO, coût d'achat réel sur la ligne, vente soldée. */
    @PostMapping("/{id}/deliver")
    public ResponseEntity<com.optimize.elykia.sale.web.dto.PosDeliveryView> deliver(
            @org.springframework.web.bind.annotation.PathVariable Long id) {
        return ResponseEntity.ok(service.deliver(id));
    }

    @GetMapping("/verify")
    public ResponseEntity<SaleReceiptView> verify(@RequestParam String code) {
        return ResponseEntity.ok(service.verify(code));
    }
}
