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

    @GetMapping("/verify")
    public ResponseEntity<SaleReceiptView> verify(@RequestParam String code) {
        return ResponseEntity.ok(service.verify(code));
    }
}
