package com.optimize.elykia.inventory.web;

import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.common.entities.util.Response;
import com.optimize.common.entities.util.ResponseUtil;
import com.optimize.common.securities.security.agency.AgencyContext;
import com.optimize.elykia.inventory.application.PackOfferService;
import com.optimize.elykia.inventory.domain.PackOperation;
import com.optimize.elykia.inventory.web.dto.PackOfferDtos;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;

/** Base Module 10 : offres crédit / comptant en brouillon et répartition par opération. */
@RestController
@RequestMapping("/api/v2/stock/pack-offers")
@RequiredArgsConstructor
@PreAuthorize("hasAnyAuthority('ROLE_CATALOG_PACK_ACTIVATE','ROLE_ADMIN')")
public class PackOfferController {

    private final PackOfferService offerService;

    @GetMapping
    public ResponseEntity<Response> list(@RequestParam(required = false) PackOperation operation) {
        return ResponseEntity.ok(ResponseUtil.successResponse(
                offerService.list(operation, AgencyContext.getCurrentAgencyId())));
    }

    @GetMapping("/allocation")
    public ResponseEntity<Response> allocation(
            @RequestParam Long catalogPackId,
            @RequestParam PackOperation operation,
            @RequestParam BigDecimal packPrice,
            @RequestParam(required = false) Long agencyId) {
        Long current = AgencyContext.getCurrentAgencyId();
        if (current != null && agencyId != null && !current.equals(agencyId)) {
            throw new CustomValidationException("Accès refusé : agence non autorisée.");
        }
        return ResponseEntity.ok(ResponseUtil.successResponse(
                offerService.allocate(catalogPackId, operation, packPrice, current != null ? current : agencyId)));
    }

    @PostMapping
    public ResponseEntity<Response> create(@RequestBody PackOfferDtos.SaveRequest request) {
        return new ResponseEntity<>(ResponseUtil.successResponse(
                offerService.createDraft(request, AgencyContext.getCurrentAgencyId())), HttpStatus.CREATED);
    }

    @PostMapping("/{id}/publish")
    public ResponseEntity<Response> publish(@PathVariable Long id) {
        offerService.publish(id);
        return ResponseEntity.ok(ResponseUtil.successResponse(Boolean.TRUE));
    }
}
