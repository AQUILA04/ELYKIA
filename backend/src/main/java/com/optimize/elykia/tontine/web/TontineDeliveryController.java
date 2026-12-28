package com.optimize.elykia.tontine.web;

import com.optimize.common.entities.util.Response;
import com.optimize.common.entities.util.ResponseUtil;
import com.optimize.elykia.shared.web.BulkCountResult;
import com.optimize.elykia.tontine.web.dto.CreateDeliveryDto;
import com.optimize.elykia.tontine.web.dto.ValidateTontineDeliveriesDto;
import com.optimize.elykia.tontine.web.dto.UpdateDeliveryItemsDto;
import com.optimize.elykia.shared.web.ElasticSearchWrapper;
import com.optimize.elykia.tontine.web.dto.TontineDeliveryDto;
import com.optimize.elykia.tontine.domain.TontineDeliveryConflictOutcome;
import com.optimize.elykia.tontine.application.TontineDeliveryService;
import com.optimize.elykia.tontine.application.TontineDeliveryWebService;
import com.optimize.elykia.tontine.application.TontineOrderReceiptPdfService;
import com.optimize.elykia.tontine.application.TontineOrderStockRequestSync;
import com.optimize.elykia.tontine.application.TontineStockReservationService;
import com.optimize.elykia.tontine.application.TontinePlannedDeliveriesPdfService;
import com.optimize.elykia.tontine.application.TontineDeliveryConflictService;
import com.optimize.elykia.tontine.application.TontinePlannedDeliveryDateService;
import com.optimize.elykia.tontine.application.TontineDeliveredCancellationService;
import com.optimize.elykia.shared.security.UserPermissionConstant;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;

@RestController
@RequiredArgsConstructor
@RequestMapping("api/v1/tontines/deliveries")
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "API de gestion des livraisons de tontine")
@CrossOrigin
public class TontineDeliveryController {

    private final TontineDeliveryService deliveryService;
    private final TontineDeliveryWebService deliveryWebService;
    private final TontineOrderReceiptPdfService orderReceiptPdfService;
    private final TontineStockReservationService stockReservationService;
    private final TontinePlannedDeliveriesPdfService plannedDeliveriesPdfService;
    private final TontineDeliveryConflictService conflictService;
    private final TontineOrderStockRequestSync stockRequestSync;
    private final TontinePlannedDeliveryDateService plannedDeliveryDateService;
    private final TontineDeliveredCancellationService deliveredCancellationService;

    @PostMapping
    @PreAuthorize("hasAnyAuthority('" + UserPermissionConstant.TONTINE_ORDER_CREATE + "', '" + UserPermissionConstant.EDIT_TONTINE + "', '" + UserPermissionConstant.ADMIN + "')")
    @Operation(summary = "Créer une commande de livraison tontine (statut ORDER_AWAITING / VALIDATED selon la permission)")
    public ResponseEntity<Response> createDelivery(@RequestBody @Valid CreateDeliveryDto dto) {
        TontineDeliveryDto delivery = deliveryService.createDelivery(dto);
        return new ResponseEntity<>(
            ResponseUtil.successResponse(delivery, "Commande de livraison créée avec succès"),
            HttpStatus.CREATED
        );
    }

    @PostMapping("/distribute")
    @PreAuthorize("hasAnyAuthority('" + UserPermissionConstant.TONTINE_DELIVER + "', '" + UserPermissionConstant.ADMIN + "')")
    @Operation(summary = "Livraison directe tontine (création + validation + remise immédiate)")
    public ResponseEntity<Response> distributeDelivery(@RequestBody @Valid CreateDeliveryDto dto) {
        TontineDeliveryDto delivery = deliveryService.distributeTontineDelivery(dto);
        return new ResponseEntity<>(
                ResponseUtil.successResponse(delivery, "Livraison directe créée avec succès"),
                HttpStatus.CREATED
        );
    }

    @GetMapping("/member/{tontineMemberId}")
    @PreAuthorize("hasAnyAuthority('" + UserPermissionConstant.CONSULT_TONTINE + "', '" + UserPermissionConstant.EDIT_TONTINE + "', '" + UserPermissionConstant.ADMIN + "')")
    @Operation(summary = "Consulter la livraison d'un membre")
    public ResponseEntity<Response> getDeliveryByMemberId(@PathVariable Long tontineMemberId) {
        TontineDeliveryDto delivery = deliveryService.getDeliveryByMemberId(tontineMemberId);
        return new ResponseEntity<>(
            ResponseUtil.successResponse(delivery), 
            HttpStatus.OK
        );
    }

    @GetMapping("/pending-count")
    @PreAuthorize("hasAnyAuthority('" + UserPermissionConstant.CONSULT_TONTINE + "', '" + UserPermissionConstant.TONTINE_ORDER_VALIDATE + "', '" + UserPermissionConstant.ADMIN + "')")
    @Operation(summary = "Compter les livraisons en attente du filtre courant")
    public ResponseEntity<Response> countPending(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dateFrom,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dateTo,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate plannedFrom,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate plannedTo,
            @RequestParam(required = false) String commercial,
            @RequestParam(required = false) String search) {
        long count = deliveryWebService.countPending(startOf(dateFrom), endOf(dateTo), plannedFrom, plannedTo, commercial, search);
        return new ResponseEntity<>(ResponseUtil.successResponse(new BulkCountResult((int) count)), HttpStatus.OK);
    }

    @PostMapping("/validate-selection")
    @PreAuthorize("hasAnyAuthority('" + UserPermissionConstant.TONTINE_ORDER_VALIDATE + "', '" + UserPermissionConstant.ADMIN + "')")
    @Operation(summary = "Valider les livraisons en attente sélectionnées")
    public ResponseEntity<Response> validateSelection(@RequestBody @Valid ValidateTontineDeliveriesDto dto) {
        int validated = deliveryService.validateSelected(dto.getDeliveryIds());
        return new ResponseEntity<>(
                ResponseUtil.successResponse(new BulkCountResult(validated), "Livraisons validées"),
                HttpStatus.OK);
    }

    @PostMapping("/validate-pending")
    @PreAuthorize("hasAnyAuthority('" + UserPermissionConstant.TONTINE_ORDER_VALIDATE + "', '" + UserPermissionConstant.ADMIN + "')")
    @Operation(summary = "Valider toutes les livraisons en attente du filtre courant")
    public ResponseEntity<Response> validatePending(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dateFrom,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dateTo,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate plannedFrom,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate plannedTo,
            @RequestParam(required = false) String commercial,
            @RequestParam(required = false) String search) {
        List<Long> ids = deliveryWebService.findPending(startOf(dateFrom), endOf(dateTo), plannedFrom, plannedTo, commercial, search)
                .stream()
                .map(delivery -> delivery.getId())
                .toList();
        int validated = ids.isEmpty() ? 0 : deliveryService.validateStillPending(ids);
        return new ResponseEntity<>(
                ResponseUtil.successResponse(new BulkCountResult(validated), "Livraisons validées"),
                HttpStatus.OK);
    }

    @PatchMapping("/{deliveryId}/validate")
    @PreAuthorize("hasAnyAuthority('" + UserPermissionConstant.TONTINE_ORDER_VALIDATE + "', '" + UserPermissionConstant.ADMIN + "')")
    @Operation(summary = "Valider une livraison en attente")
    public ResponseEntity<Response> validateDelivery(@PathVariable Long deliveryId) {
        TontineDeliveryDto delivery = deliveryService.validateDelivery(deliveryId);
        return new ResponseEntity<>(
            ResponseUtil.successResponse(delivery, "Livraison validée avec succès"),
            HttpStatus.OK
        );
    }

    @GetMapping("/validated")
    @PreAuthorize("hasAnyAuthority('" + UserPermissionConstant.CONSULT_TONTINE + "', '" + UserPermissionConstant.STOREKEEPER + "', '" + UserPermissionConstant.STOREKEEPER_MANAGER + "', '" + UserPermissionConstant.ADMIN + "')")
    @Operation(summary = "Lister les livraisons validées, prêtes à être servies")
    public ResponseEntity<Response> getValidatedDeliveries(Pageable pageable) {
        Page<TontineDeliveryDto> deliveries = deliveryService.getValidatedDeliveries(pageable);
        return new ResponseEntity<>(
            ResponseUtil.successResponse(deliveries),
            HttpStatus.OK
        );
    }

    @GetMapping("/{deliveryId}/stock-request-impact")
    @Operation(summary = "Demandes de stock touchées si les articles de cette commande changent")
    public ResponseEntity<Response> stockRequestImpact(@PathVariable Long deliveryId) {
        return new ResponseEntity<>(
                ResponseUtil.successResponse(stockRequestSync.preview(deliveryId)),
                HttpStatus.OK);
    }

    @PutMapping("/{deliveryId}/items")
    @PreAuthorize("hasAnyAuthority('" + UserPermissionConstant.TONTINE_ORDER_CREATE + "', '" + UserPermissionConstant.EDIT_TONTINE + "', '" + UserPermissionConstant.ADMIN + "')")
    @Operation(summary = "Modifier les articles d'une commande pas encore livrée")
    public ResponseEntity<Response> replaceItems(
            @PathVariable Long deliveryId,
            @RequestBody @Valid UpdateDeliveryItemsDto dto) {
        String stockRequestNotice = stockRequestSync.preview(deliveryId).getMessage();
        TontineDeliveryDto delivery = deliveryService.replaceItems(
                deliveryId, dto.getItems(), dto.isUpdatePlannedDate(), dto.getPlannedDeliveryDate());
        String message = stockRequestNotice == null || stockRequestNotice.isBlank()
                ? "Commande mise à jour"
                : "Commande mise à jour. " + stockRequestNotice;
        return new ResponseEntity<>(
                ResponseUtil.successResponse(delivery, message),
                HttpStatus.OK);
    }

    @PatchMapping("/{deliveryId}/planned-delivery-date")
    @PreAuthorize("hasAnyAuthority('" + UserPermissionConstant.CHANGE_TONTINE_PLANNED_DATE + "', '" + UserPermissionConstant.ADMIN + "')")
    @Operation(summary = "Changer uniquement la date de livraison prévue")
    public ResponseEntity<Response> changePlannedDeliveryDate(
            @PathVariable Long deliveryId,
            @RequestBody @Valid com.optimize.elykia.tontine.web.dto.ChangePlannedDeliveryDateDto dto) {
        TontineDeliveryDto delivery = plannedDeliveryDateService.change(deliveryId, dto.getPlannedDeliveryDate());
        return new ResponseEntity<>(
                ResponseUtil.successResponse(delivery, "Date de livraison prévue mise à jour"),
                HttpStatus.OK);
    }

    @PostMapping("/{deliveryId}/cancel")
    @PreAuthorize("hasAnyAuthority('" + UserPermissionConstant.CANCEL_TONTINE_ORDER + "', '" + UserPermissionConstant.ADMIN + "')")
    @Operation(summary = "Annuler une commande tontine pas encore remise")
    public ResponseEntity<Response> cancelOrder(@PathVariable Long deliveryId) {
        TontineDeliveryDto delivery = deliveryService.cancelOrder(deliveryId);
        return new ResponseEntity<>(
                ResponseUtil.successResponse(delivery, "Commande annulée"),
                HttpStatus.OK);
    }

    @PostMapping("/{deliveryId}/cancel-delivered")
    @PreAuthorize("hasAnyAuthority('" + UserPermissionConstant.CANCEL_TONTINE_DELIVERY + "', '" + UserPermissionConstant.ADMIN + "')")
    @Operation(summary = "Annuler une livraison tontine déjà remise")
    public ResponseEntity<Response> cancelDelivered(
            @PathVariable Long deliveryId,
            @RequestBody @Valid com.optimize.elykia.tontine.web.dto.CancelDeliveredTontineDeliveryDto dto) {
        var cancelled = deliveredCancellationService.cancel(deliveryId, dto.getReason());
        return new ResponseEntity<>(
                ResponseUtil.successResponse(deliveryService.toDto(cancelled), "Livraison annulée"),
                HttpStatus.OK);
    }

    @PatchMapping("/{deliveryId}/deliver")
    @PreAuthorize("hasAnyAuthority('" + UserPermissionConstant.TONTINE_DELIVER + "', '" + UserPermissionConstant.ADMIN + "')")
    @Operation(summary = "Marquer une livraison comme servie (remise au client par le commercial)")
    public ResponseEntity<Response> deliverDelivery(@PathVariable Long deliveryId) {
        TontineDeliveryDto delivery = deliveryService.deliverDelivery(deliveryId);
        return new ResponseEntity<>(
            ResponseUtil.successResponse(delivery, "Livraison marquée comme servie"),
            HttpStatus.OK
        );
    }

    @PatchMapping("/{deliveryId}/cancel-overdue-settlement")
    @PreAuthorize("hasAnyAuthority('" + UserPermissionConstant.TONTINE_DELIVER + "', '" + UserPermissionConstant.ADMIN + "')")
    @Operation(summary = "Annuler une remise soldée sans marchandise après imputation du crédit échu")
    public ResponseEntity<Response> cancelOverdueSettlement(@PathVariable Long deliveryId) {
        TontineDeliveryDto delivery = deliveryService.cancelOverdueSettlement(deliveryId);
        return new ResponseEntity<>(
            ResponseUtil.successResponse(delivery, "Imputation du crédit échu annulée"),
            HttpStatus.OK
        );
    }

    @GetMapping("/verify")
    @PreAuthorize("hasAnyAuthority('" + UserPermissionConstant.CONSULT_TONTINE + "', '" + UserPermissionConstant.EDIT_TONTINE + "', '" + UserPermissionConstant.ADMIN + "')")
    @Operation(summary = "Vérifier qu'un reçu de commande tontine provient d'Elykia")
    public ResponseEntity<Response> verifyReceipt(@RequestParam String code) {
        return new ResponseEntity<>(
                ResponseUtil.successResponse(orderReceiptPdfService.verify(code)),
                HttpStatus.OK);
    }

    @GetMapping("/reservations")
    @PreAuthorize("hasAnyAuthority('" + UserPermissionConstant.CONSULT_TONTINE + "', '" + UserPermissionConstant.EDIT_TONTINE + "', '" + UserPermissionConstant.STOREKEEPER + "', '" + UserPermissionConstant.ADMIN + "')")
    @Operation(summary = "Réservations indicatives du stock tontine d'un commercial : quantités déjà commandées par article")
    public ResponseEntity<Response> getStockReservations(@RequestParam(required = false) String commercial) {
        return new ResponseEntity<>(
                ResponseUtil.successResponse(stockReservationService.reservationsFor(commercial)),
                HttpStatus.OK);
    }

    @GetMapping("/planned/pdf")
    @PreAuthorize("hasAnyAuthority('" + UserPermissionConstant.CONSULT_TONTINE + "', '" + UserPermissionConstant.EDIT_TONTINE + "', '" + UserPermissionConstant.STOREKEEPER + "', '" + UserPermissionConstant.ADMIN + "')")
    @Operation(summary = "PDF des membres à livrer à une date prévue (commandes non encore remises)")
    public ResponseEntity<byte[]> downloadPlannedDeliveries(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @RequestParam(required = false) String commercial) {
        byte[] pdf = plannedDeliveriesPdfService.generate(date, commercial);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=membres-a-livrer-" + date + ".pdf")
                .contentType(MediaType.APPLICATION_PDF)
                .body(pdf);
    }

    @GetMapping("/{id}/receipt")
    @PreAuthorize("hasAnyAuthority('" + UserPermissionConstant.CONSULT_TONTINE + "', '" + UserPermissionConstant.EDIT_TONTINE + "', '" + UserPermissionConstant.TONTINE_DELIVER + "', '" + UserPermissionConstant.ADMIN + "')")
    @Operation(summary = "Télécharger le reçu PDF d'une commande tontine")
    public ResponseEntity<byte[]> downloadReceipt(@PathVariable Long id) {
        byte[] pdf = orderReceiptPdfService.generate(id);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=recu-commande-tontine-" + id + ".pdf")
                .contentType(MediaType.APPLICATION_PDF)
                .body(pdf);
    }

    @GetMapping("/list")
    @PreAuthorize("hasAnyAuthority('" + UserPermissionConstant.CONSULT_TONTINE + "', '" + UserPermissionConstant.EDIT_TONTINE + "', '" + UserPermissionConstant.STOREKEEPER + "', '" + UserPermissionConstant.ADMIN + "')")
    @Operation(summary = "Lister les livraisons avec filtres commercial, période et recherche")
    public ResponseEntity<Response> getDeliveries(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dateFrom,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dateTo,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate plannedFrom,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate plannedTo,
            @RequestParam(defaultValue = "false") boolean plannedMissing,
            @RequestParam(required = false) String commercial,
            @RequestParam(required = false) String search,
            Pageable pageable) {
        LocalDateTime startDateTime = dateFrom != null ? dateFrom.atStartOfDay() : null;
        LocalDateTime endDateTime = dateTo != null ? dateTo.atTime(LocalTime.MAX) : null;

        return new ResponseEntity<>(
                ResponseUtil.successResponse(
                        deliveryWebService.getDeliveriesForWeb(startDateTime, endDateTime, plannedFrom, plannedTo, plannedMissing, commercial, search, pageable)),
                HttpStatus.OK);
    }

    @GetMapping("/summary")
    @PreAuthorize("hasAuthority('" + UserPermissionConstant.KPI_FINANCIER_TONTINE_LIVRAISON + "')")
    @Operation(summary = "KPI des livraisons filtrées par commercial, période et recherche")
    public ResponseEntity<Response> getDeliveryKpiSummary(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dateFrom,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dateTo,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate plannedFrom,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate plannedTo,
            @RequestParam(required = false) String commercial,
            @RequestParam(required = false) String search) {
        LocalDateTime startDateTime = dateFrom != null ? dateFrom.atStartOfDay() : null;
        LocalDateTime endDateTime = dateTo != null ? dateTo.atTime(LocalTime.MAX) : null;

        return new ResponseEntity<>(
                ResponseUtil.successResponse(
                        deliveryWebService.getKpiSummary(startDateTime, endDateTime, plannedFrom, plannedTo, commercial, search)),
                HttpStatus.OK);
    }

    @PostMapping("/elasticsearch")
    @PreAuthorize("hasAnyAuthority('" + UserPermissionConstant.CONSULT_TONTINE + "', '" + UserPermissionConstant.EDIT_TONTINE + "', '" + UserPermissionConstant.STOREKEEPER + "', '" + UserPermissionConstant.ADMIN + "')")
    @Operation(summary = "Recherche élastique sur les livraisons et les informations client associées")
    public ResponseEntity<Response> elasticSearch(
            @RequestBody ElasticSearchWrapper wrapper,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dateFrom,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dateTo,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate plannedFrom,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate plannedTo,
            @RequestParam(required = false) String commercial,
            Pageable pageable) {
        LocalDateTime startDateTime = dateFrom != null ? dateFrom.atStartOfDay() : null;
        LocalDateTime endDateTime = dateTo != null ? dateTo.atTime(LocalTime.MAX) : null;

        return new ResponseEntity<>(
                ResponseUtil.successResponse(deliveryWebService.elasticsearch(
                        wrapper.getKeyword(), startDateTime, endDateTime, plannedFrom, plannedTo, commercial, pageable)),
                HttpStatus.OK);
    }

    @GetMapping("/conflicts")
    @PreAuthorize("hasAnyAuthority('" + UserPermissionConstant.ADMIN + "', '" + UserPermissionConstant.DEL_TONTINE + "')")
    @Operation(summary = "Journal des doublons : secondes commandes ou livraisons saisies pour un même membre (fusionnées ou refusées)")
    public ResponseEntity<Response> getConflicts(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dateFrom,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dateTo,
            @RequestParam(required = false) String commercial,
            @RequestParam(required = false) TontineDeliveryConflictOutcome outcome,
            Pageable pageable) {
        return new ResponseEntity<>(
                ResponseUtil.successResponse(conflictService.search(dateFrom, dateTo, commercial, outcome, pageable)),
                HttpStatus.OK);
    }

    private LocalDateTime startOf(LocalDate date) {
        return date != null ? date.atStartOfDay() : null;
    }

    private LocalDateTime endOf(LocalDate date) {
        return date != null ? date.atTime(LocalTime.MAX) : null;
    }
}
