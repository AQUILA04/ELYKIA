package com.optimize.elykia.inventory.web;

import com.optimize.common.entities.util.Response;
import com.optimize.common.entities.util.ResponseUtil;
import com.optimize.elykia.inventory.application.CatalogPackService;
import com.optimize.elykia.inventory.domain.CatalogPackStatus;
import com.optimize.elykia.inventory.web.dto.CatalogPackDtos;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

/**
 * Catalogue commun des packs — Stock &gt; Packs.
 * Brouillon : {@code ROLE_CATALOG_PACK_DRAFT}. Activation et archivage : {@code ROLE_CATALOG_PACK_ACTIVATE}.
 */
@RestController
@RequestMapping("/api/v2/stock/packs")
@RequiredArgsConstructor
public class CatalogPackController {

    private static final String VIEW = "hasAnyAuthority('ROLE_CATALOG_PACK_DRAFT','ROLE_CATALOG_PACK_ACTIVATE',"
            + "'ROLE_TONTINE_PACK_MANAGE','ROLE_ADMIN')";
    private static final String DRAFT = "hasAnyAuthority('ROLE_CATALOG_PACK_DRAFT','ROLE_CATALOG_PACK_ACTIVATE','ROLE_ADMIN')";
    private static final String ACTIVATE = "hasAnyAuthority('ROLE_CATALOG_PACK_ACTIVATE','ROLE_ADMIN')";

    private final CatalogPackService catalogPackService;

    @GetMapping
    @PreAuthorize(VIEW)
    public ResponseEntity<Response> list(
            @RequestParam(required = false) CatalogPackStatus status,
            @RequestParam(required = false) String q,
            Pageable pageable) {
        return ResponseEntity.ok(ResponseUtil.successResponse(catalogPackService.list(status, q, pageable)));
    }

    @GetMapping("/{id}")
    @PreAuthorize(VIEW)
    public ResponseEntity<Response> get(@PathVariable Long id) {
        return ResponseEntity.ok(ResponseUtil.successResponse(catalogPackService.get(id)));
    }

    @GetMapping("/{id}/history")
    @PreAuthorize(VIEW)
    public ResponseEntity<Response> history(@PathVariable Long id) {
        return ResponseEntity.ok(ResponseUtil.successResponse(catalogPackService.history(id)));
    }

    @PostMapping
    @PreAuthorize(DRAFT)
    public ResponseEntity<Response> create(@RequestBody CatalogPackDtos.SaveRequest request) {
        return new ResponseEntity<>(
                ResponseUtil.successResponse(catalogPackService.createDraft(request)), HttpStatus.CREATED);
    }

    @PutMapping("/{id}")
    @PreAuthorize(DRAFT)
    public ResponseEntity<Response> update(@PathVariable Long id, @RequestBody CatalogPackDtos.SaveRequest request) {
        return ResponseEntity.ok(ResponseUtil.successResponse(catalogPackService.update(id, request)));
    }

    @PostMapping("/{id}/activate")
    @PreAuthorize(ACTIVATE)
    public ResponseEntity<Response> activate(@PathVariable Long id) {
        return ResponseEntity.ok(ResponseUtil.successResponse(catalogPackService.activate(id)));
    }

    @PostMapping("/{id}/archive")
    @PreAuthorize(ACTIVATE)
    public ResponseEntity<Response> archive(@PathVariable Long id) {
        return ResponseEntity.ok(ResponseUtil.successResponse(catalogPackService.archive(id)));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize(ACTIVATE)
    public ResponseEntity<Response> delete(@PathVariable Long id) {
        catalogPackService.deleteIfUnused(id);
        return ResponseEntity.ok(ResponseUtil.successResponse(Boolean.TRUE));
    }
}
