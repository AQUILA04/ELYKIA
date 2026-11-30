package com.optimize.elykia.sale.web;

import com.optimize.elykia.sale.application.CreditService;
import com.optimize.elykia.sale.web.dto.CreditRespDto;
import com.optimize.elykia.sale.web.dto.DistributeArticleDto;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Contrat de distribution v2 : mobile (en ligne ou rejeu hors ligne) et web, même service.
 * Idempotent par {@code reference} générée sur le poste ; un refus renvoie HTTP 400 avec le motif,
 * historisé dans {@code sale_sync_failure}.
 */
@RestController
@RequestMapping("/api/v2/sales/distributions")
@CrossOrigin
public class SaleDistributionController {

    private final CreditService creditService;

    public SaleDistributionController(CreditService creditService) {
        this.creditService = creditService;
    }

    @PostMapping
    public ResponseEntity<CreditRespDto> distribute(@RequestBody @Valid DistributeArticleDto dto) {
        return ResponseEntity.ok(creditService.distributeArticlesV2(dto));
    }
}
