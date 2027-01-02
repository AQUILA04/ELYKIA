package com.optimize.elykia.sale.web;


import com.optimize.elykia.sale.web.dto.BulkCreditCarnetVerificationDto;
import com.optimize.elykia.sale.web.dto.ChangeCollectorDto;
import com.optimize.elykia.sale.web.dto.ChangeDailyStakeDto;
import com.optimize.elykia.sale.web.dto.CollectorDailyStakeDto;
import com.optimize.elykia.sale.web.dto.CreateCreditFieldControlDto;
import com.optimize.elykia.sale.web.dto.CreditCarnetVerificationDto;
import com.optimize.elykia.sale.web.dto.CreditDto;
import com.optimize.elykia.sale.web.dto.CreditListSummaryRequestDto;
import com.optimize.elykia.sale.web.dto.CreditSearchDto;
import com.optimize.elykia.sale.web.dto.CreditTimelineDto;
import com.optimize.elykia.sale.web.dto.DistributeArticleDto;
import com.optimize.elykia.sale.web.dto.SoldArticleSearchDto;
import com.optimize.elykia.sale.web.dto.SpecialDailyStakeDto;
import com.optimize.elykia.shared.web.ElasticSearchWrapper;
import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.common.entities.util.Response;
import com.optimize.common.entities.util.ResponseUtil;
import com.optimize.elykia.sale.domain.CreditStatus;
import com.optimize.elykia.sale.application.CreditArticlesService;
import com.optimize.elykia.sale.application.CreditCarnetVerificationService;
import com.optimize.elykia.sale.application.CreditFieldControlService;
import com.optimize.elykia.sale.application.CreditReturnHistoryService;
import com.optimize.elykia.sale.application.CreditListSummaryService;
import com.optimize.elykia.sale.api.BatchRecoveryResult;
import com.optimize.elykia.sale.api.CreditRecoveryUseCase;
import com.optimize.elykia.sale.api.FormerPortfolioCreditPort;
import com.optimize.elykia.sale.api.RecordRecoveryBatchCommand;
import com.optimize.elykia.sale.api.RecordRecoveryCommand;
import com.optimize.elykia.sale.api.SalePdfExportPort;
import com.optimize.elykia.sale.application.CreditService;
import com.optimize.elykia.sale.application.CreditTimelineService;
import com.optimize.elykia.sale.application.RecoveryEntryService;
import com.optimize.elykia.sale.domain.RecoverySource;
import com.optimize.elykia.shared.security.UserPermissionConstant;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.InputStreamResource;
import org.springframework.core.io.Resource;
import org.springframework.data.domain.*;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import com.optimize.elykia.sale.web.dto.BulkChangeCollectorDto;
import com.optimize.elykia.sale.web.dto.UnifiedRecoveryBatchDto;

@RestController
@RequiredArgsConstructor
@RequestMapping("api/v1/credits")
@SecurityRequirement(name = "bearerAuth")
@Slf4j
@Tag(name = "API de gestion des crédits")
@CrossOrigin
public class CreditController {

    private final CreditService creditService;
    private final FormerPortfolioCreditPort formerPortfolioService;
    private final CreditTimelineService creditTimelineService;
    private final CreditRecoveryUseCase creditRecoveryUseCase;
    private final SalePdfExportPort salePdfExportPort;
    private final CreditReturnHistoryService creditReturnHistoryService;
    private final CreditArticlesService creditArticlesService;
    private final CreditListSummaryService creditListSummaryService;
    private final CreditFieldControlService creditFieldControlService;
    private final CreditCarnetVerificationService creditCarnetVerificationService;
    private final RecoveryEntryService recoveryEntryService;

    @PostMapping
    public ResponseEntity<Response> createCredit(@RequestBody @Valid CreditDto dto) throws Exception {
        return new ResponseEntity<>(ResponseUtil.successResponse(creditService.createCredit(dto)), HttpStatus.CREATED);
    }

    @PostMapping("/fetch")
    public ResponseEntity<Response> fetch(@RequestBody CreditSearchDto dto, Pageable pageable) {
        return new ResponseEntity<>(ResponseUtil.successResponse(creditService.searchCredits(dto, pageable)), HttpStatus.OK);
    }

    @PostMapping("/articles-vendus/search")
    @PreAuthorize("hasAnyRole('ADMIN', 'MANAGER', 'RECOVERY_MANAGER', 'REPORT', 'CONSULT_DASHBOARD')")
    public ResponseEntity<Response> searchSoldArticles(@RequestBody com.optimize.elykia.sale.web.dto.SoldArticleSearchDto dto, Pageable pageable) {
        return new ResponseEntity<>(ResponseUtil.successResponse(creditArticlesService.searchSoldArticles(dto, pageable)), HttpStatus.OK);
    }

    @PostMapping("/articles-vendus/export")
    @PreAuthorize("hasAnyRole('ADMIN', 'MANAGER', 'RECOVERY_MANAGER', 'REPORT', 'CONSULT_DASHBOARD')")
    public ResponseEntity<byte[]> exportSoldArticles(@RequestBody com.optimize.elykia.sale.web.dto.SoldArticleSearchDto dto) {
        byte[] pdfBytes = creditArticlesService.generatePdfExport(dto);
        
        org.springframework.http.HttpHeaders headers = new org.springframework.http.HttpHeaders();
        headers.setContentType(org.springframework.http.MediaType.APPLICATION_PDF);
        headers.setContentDispositionFormData("filename", "articles_vendus.pdf");
        
        return new ResponseEntity<>(pdfBytes, headers, HttpStatus.OK);
    }

    @PostMapping("/list-summary")
    @PreAuthorize("hasAuthority('" + UserPermissionConstant.KPI_FINANCIER_VENTE + "')")
    public ResponseEntity<Response> listSummary(@RequestBody @Valid CreditListSummaryRequestDto request) {
        return new ResponseEntity<>(ResponseUtil.successResponse(
                creditListSummaryService.summarize(request.startDate(), request.endDate(), request.search())),
                HttpStatus.OK);
    }


    @PutMapping(value = "{id}")
    public ResponseEntity<Response> updateCredit(@RequestBody CreditDto dto, @PathVariable Long id) {
        return new ResponseEntity<>(ResponseUtil.successResponse(creditService.updateCredit(dto, id)), HttpStatus.OK);
    }

    @GetMapping(value = "{id}")
    public ResponseEntity<Response> getOne(@PathVariable Long id) {
        FormerPortfolioCreditPort.AccessLevel access = formerPortfolioService.decideCredit(id);
        if (access == FormerPortfolioCreditPort.AccessLevel.DENIED) {
            throw new CustomValidationException(formerPortfolioService.deniedMessage());
        }
        Object body = access == FormerPortfolioCreditPort.AccessLevel.FORMER
                ? formerPortfolioService.getFormerCredit(id)
                : creditService.getByIdWithSourceStocks(id);
        return new ResponseEntity<>(ResponseUtil.successResponse(body), HttpStatus.OK);
    }

    @GetMapping(value = "{id}/client-reliquat")
    public ResponseEntity<Response> getClientReliquat(@PathVariable Long id) {
        formerPortfolioService.assertFullCredit(id);
        return new ResponseEntity<>(ResponseUtil.successResponse(creditService.getClientReliquatAmount(id)), HttpStatus.OK);
    }

    @GetMapping(value = "timeline/{creditId}")
    public ResponseEntity<Response> getCreditDetails(@PathVariable Long creditId) {
        return new ResponseEntity<>(ResponseUtil.successResponse(readCreditTimelines(creditId)), HttpStatus.OK);
    }

    @GetMapping
    public ResponseEntity<Response> getAll(Pageable pageable,
            @RequestParam(name = "search", required = false, defaultValue = "") String searchTerm) {
        Sort sort = Sort.by(Sort.Direction.DESC, "id");
        pageable = PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(), sort);

        // On passe le searchTerm au service
        return new ResponseEntity<>(ResponseUtil.successResponse(creditService.getAll(pageable, searchTerm)),
                HttpStatus.OK);
    }

    @GetMapping(value = "validated")
    public ResponseEntity<Response> getAllValidated(String collector, Pageable pageable) {
        return new ResponseEntity<>(
                ResponseUtil.successResponse(creditService.getAllValidatedCredit(collector, pageable)), HttpStatus.OK);
    }

    @GetMapping(value = "history")
    public ResponseEntity<Response> getCreditHistories(Pageable pageable) {
        return new ResponseEntity<>(ResponseUtil.successResponse(creditService.getCreditHistories(pageable)),
                HttpStatus.OK);
    }

    @GetMapping(value = "return-history/{creditId}")
    public ResponseEntity<Response> getCreditReturnHistory(@PathVariable Long creditId) {
        return new ResponseEntity<>(
                ResponseUtil.successResponse(creditReturnHistoryService.getHistoryByCreditId(creditId)), HttpStatus.OK);
    }

    @DeleteMapping(value = "{id}")
    public ResponseEntity<Response> delete(@PathVariable Long id) {
        return new ResponseEntity<>(ResponseUtil.successResponse(creditService.deleteSoft(id)), HttpStatus.OK);
    }

    @PatchMapping(value = "{id}/cancel-cash")
    public ResponseEntity<Response> cancelCashSale(@PathVariable Long id) {
        creditService.cancelPendingCashSale(id);
        return new ResponseEntity<>(ResponseUtil.successResponse(Boolean.TRUE), HttpStatus.OK);
    }

    @PostMapping(value = "daily-stake")
    public ResponseEntity<Response> dailyStake(@RequestBody @Valid CreditTimelineDto dto) {
        RecordRecoveryCommand command = new RecordRecoveryCommand(
                dto.getCreditId(),
                dto.getAmount(),
                dto.getReference(),
                dto.getCollector(),
                dto.getReliquatGeneratedAmount(),
                dto.getReliquatUsedAmount(),
                dto.getOperationConsentCode(),
                dto.getConfirmedAmount(),
                dto.getSyncConsentCode(),
                RecoverySource.WEB_SINGLE
        );
        return new ResponseEntity<>(ResponseUtil.successResponse(creditRecoveryUseCase.recordRecovery(command)),
                HttpStatus.CREATED);
    }

    @GetMapping(value = "to-collect")
    public ResponseEntity<Response> creditsToCollect(
            @RequestParam(required = false) String collector,
            @RequestParam(required = false) String search,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "25") int size) {
        return new ResponseEntity<>(ResponseUtil.successResponse(
                recoveryEntryService.creditsToCollect(collector, search, page, size)), HttpStatus.OK);
    }

    @PostMapping(value = "recoveries/batch")
    public ResponseEntity<Response> recordRecoveryBatch(@RequestBody @Valid UnifiedRecoveryBatchDto dto) {
        RecoverySource source = RecoverySource.fromStringOrDefault(dto.getSource(), RecoverySource.MOBILE_SYNC);
        if (source == RecoverySource.WEB_TFJ_BATCH) {
            recoveryEntryService.assertMayEnterFor(dto.getCollector());
        }
        List<RecordRecoveryCommand> items = dto.getRecoveries().stream()
                .map(unit -> new RecordRecoveryCommand(
                        unit.getCreditId(),
                        unit.getAmount(),
                        unit.getRecoveryId(),
                        dto.getCollector(),
                        unit.getReliquatGeneratedAmount(),
                        unit.getReliquatUsedAmount(),
                        unit.getOperationConsentCode(),
                        unit.getConfirmedAmount(),
                        dto.getSyncConsentCode(),
                        source,
                        unit.getOperationDate()
                ))
                .toList();
        BatchRecoveryResult result = creditRecoveryUseCase.recordRecoveryBatch(
                new RecordRecoveryBatchCommand(dto.getCollector(), dto.getSyncConsentCode(), items, false));
        return new ResponseEntity<>(
                ResponseUtil.successResponse(CreditTimelineService.toLegacyResponse(result)),
                HttpStatus.CREATED);
    }

    @DeleteMapping(value = "timelines/{id}")
    @PreAuthorize("hasAnyRole('" + UserPermissionConstant.CANCEL_RECOVERY + "', '" + UserPermissionConstant.ADMIN + "')")
    public ResponseEntity<Response> cancelRecovery(@PathVariable Long id) {
        return new ResponseEntity<>(ResponseUtil.successResponse(creditRecoveryUseCase.cancelRecovery(id)),
                HttpStatus.OK);
    }


    @PatchMapping(value = "validate/{creditId}")
    public ResponseEntity<Response> validateCredit(@PathVariable Long creditId) {
        return new ResponseEntity<>(ResponseUtil.successResponse(creditService.validateCredit(creditId)),
                HttpStatus.OK);
    }

    /**
     * @deprecated contrat de la première génération (applications mobiles 3.3.x et antérieures).
     * Utiliser {@code POST /api/v2/sales/distributions}. Supprimé au nettoyage après la mise en production.
     */
    @Deprecated(since = "2.26.0", forRemoval = true)
    @PatchMapping(value = "distribute-articles")
    public ResponseEntity<Response> distributeArticle(@RequestBody @Valid DistributeArticleDto dto) {
        return new ResponseEntity<>(ResponseUtil.successResponse(creditService.distributeArticlesV2(dto)),
                HttpStatus.OK);
    }

    @PatchMapping(value = "start/{creditId}")
    public ResponseEntity<Response> startCredit(@PathVariable Long creditId) {
        return new ResponseEntity<>(ResponseUtil.successResponse(creditService.startCredit(creditId, Boolean.FALSE)),
                HttpStatus.OK);
    }

    @PatchMapping(value = "change-daily-stake")
    public ResponseEntity<Response> changeDailyStake(@RequestBody ChangeDailyStakeDto dto) {
        return new ResponseEntity<>(ResponseUtil.successResponse(creditService.changeDailyStake(dto)), HttpStatus.OK);
    }

    @GetMapping(value = "{id}/daily-stake-history")
    public ResponseEntity<Response> getDailyStakeHistory(@PathVariable Long id) {
        return new ResponseEntity<>(ResponseUtil.successResponse(creditService.getDailyStakeHistory(id)), HttpStatus.OK);
    }

    /**
     * @deprecated Utiliser {@code POST /api/v1/credits/recoveries/batch}. Conservé pour rétrocompatibilité APK.
     */
    @Deprecated(since = "2.17.0")
    @PostMapping(value = "default-daily-stake")
    public ResponseEntity<Response> defaultDailyStake(@RequestBody @Valid CollectorDailyStakeDto dto) {
        return new ResponseEntity<>(
                ResponseUtil.successResponse(creditTimelineService.defaultDailyStakeByCollector(dto)),
                HttpStatus.CREATED);
    }

    /**
     * @deprecated Utiliser {@code POST /api/v1/credits/recoveries/batch}. Conservé pour rétrocompatibilité APK.
     */
    @Deprecated(since = "2.17.0")
    @PostMapping(value = "special-daily-stake")
    public ResponseEntity<Response> specialDailyStake(@RequestBody @Valid SpecialDailyStakeDto dto) {
        return new ResponseEntity<>(
                ResponseUtil.successResponse(creditTimelineService.specialDailyStakeByCollector(dto)),
                HttpStatus.CREATED);
    }

    @PostMapping(value = "elasticsearch")
    public ResponseEntity<Response> elasticSearch(@RequestBody ElasticSearchWrapper wrapper, Pageable pageable) {
        return new ResponseEntity<>(
                ResponseUtil.successResponse(creditService.elasticsearch(wrapper.getKeyword(), pageable)),
                HttpStatus.OK);
    }

    @GetMapping(value = "by-collector")
    public ResponseEntity<Response> getAllByCollector(Pageable pageable) {
        pageable = PageRequest.of(pageable.getPageNumber(), pageable.getPageSize());
        return new ResponseEntity<>(ResponseUtil.successResponse(creditService.getCreditByCollector(pageable)),
                HttpStatus.OK);
    }

    @GetMapping(value = "by-commercial/{collector}")
    public ResponseEntity<Response> getAllByCollectors(@PathVariable String collector, Pageable pageable) {
        pageable = PageRequest.of(pageable.getPageNumber(), pageable.getPageSize());
        return new ResponseEntity<>(
                ResponseUtil.successResponse(creditService.getCreditByCollectors(collector, pageable)), HttpStatus.OK);
    }

    @GetMapping(value = "history/by-commercial/{collector}")
    public ResponseEntity<Response> getAllHistoryByCollectors(@PathVariable String collector, Pageable pageable) {
        pageable = PageRequest.of(pageable.getPageNumber(), pageable.getPageSize());
        return new ResponseEntity<>(
                ResponseUtil.successResponse(creditService.getCreditHistoryByCollectors(collector, pageable)),
                HttpStatus.OK);
    }

    @GetMapping(value = "ending/by-commercial/{collector}")
    public ResponseEntity<Response> getEndingByCollectors(@PathVariable String collector, Pageable pageable) {
        pageable = PageRequest.of(pageable.getPageNumber(), pageable.getPageSize());
        return new ResponseEntity<>(
                ResponseUtil.successResponse(creditService.getEndingCreditsByCommercial(collector, pageable)),
                HttpStatus.OK);
    }

    @GetMapping(value = "delayed/by-commercial/{collector}")
    public ResponseEntity<Response> getDelayedByCollectors(@PathVariable String collector, Pageable pageable) {
        pageable = PageRequest.of(pageable.getPageNumber(), pageable.getPageSize());
        return new ResponseEntity<>(
                ResponseUtil.successResponse(creditService.getDelayedCreditsByCommercial(collector, pageable)),
                HttpStatus.OK);
    }



    @GetMapping(value = "stock-output/by-commercial/{collector}")
    public ResponseEntity<Response> getCommercialStockOutput(@PathVariable String collector) {
        return new ResponseEntity<>(ResponseUtil.successResponse(creditService.getCommercialStockOutput(collector)),
                HttpStatus.OK);
    }

    @GetMapping(value = "by-collector/all")
    public ResponseEntity<Response> getAllByCollector() {
        return new ResponseEntity<>(ResponseUtil.successResponse(creditService.getCreditByCollector()), HttpStatus.OK);
    }

    @GetMapping(value = "by-collector/all-grouped")
    public ResponseEntity<Response> getAllByCollectorV2() {
        return new ResponseEntity<>(ResponseUtil.successResponse(creditService.getCreditByCollectorV2()),
                HttpStatus.OK);
    }

    @GetMapping(value = "item-release-sheet/pdf/{username}")
    public Resource generateItemReleaseSheetPdf(@PathVariable String username) throws Exception {
        return new InputStreamResource(salePdfExportPort.printItemReleaseSheetPdf(username, null));
    }

    @GetMapping(value = "item-release-sheet/pdf/current-date")
    public ResponseEntity<Response> generateItemReleaseSheetPdf() throws Exception {
        return new ResponseEntity<>(ResponseUtil.successResponse(salePdfExportPort.generateItemReleasePdfForCurrentDate()),
                HttpStatus.OK);
    }


    @GetMapping(value = "client-details/{clientId}")
    public ResponseEntity<Response> getClientDetails(@PathVariable Long clientId) {
        return new ResponseEntity<>(ResponseUtil.successResponse(creditService.getClientDetails(clientId)),
                HttpStatus.OK);
    }

    @GetMapping(value = "by-client/{clientId}")
    public ResponseEntity<Response> getCreditsByClient(@PathVariable Long clientId, Pageable pageable) {
        pageable = PageRequest.of(pageable.getPageNumber(), pageable.getPageSize());
        return new ResponseEntity<>(
                ResponseUtil.successResponse(
                        creditService.getCreditsByClientAndStatus(clientId, CreditStatus.INPROGRESS, pageable)),
                HttpStatus.OK);
    }


    @GetMapping(value = "{creditId}/timelines")
    public ResponseEntity<Response> getTimelines(@PathVariable Long creditId, Pageable pageable) {
        FormerPortfolioCreditPort.AccessLevel access = formerPortfolioService.decideCredit(creditId);
        if (access == FormerPortfolioCreditPort.AccessLevel.FORMER) {
            return new ResponseEntity<>(
                    ResponseUtil.successResponse(formerPortfolioService.ownCreditTimelines(creditId)), HttpStatus.OK);
        }
        if (access == FormerPortfolioCreditPort.AccessLevel.DENIED) {
            throw new CustomValidationException(formerPortfolioService.deniedMessage());
        }
        pageable = PageRequest.of(pageable.getPageNumber(), pageable.getPageSize());
        return new ResponseEntity<>(ResponseUtil.successResponse(creditService.getTimelines(creditId, pageable)),
                HttpStatus.OK);
    }

    @GetMapping(value = "timelines/by-client/{clientId}")
    public ResponseEntity<Response> getTimelinesByClient(@PathVariable Long clientId, Pageable pageable) {
        pageable = PageRequest.of(pageable.getPageNumber(), pageable.getPageSize());
        return new ResponseEntity<>(
                ResponseUtil.successResponse(creditService.getTimelinesByClient(clientId, pageable)), HttpStatus.OK);
    }

    @GetMapping(value = "history/by-client/{clientId}")
    public ResponseEntity<Response> getCreditsHistoryByClient(@PathVariable Long clientId, Pageable pageable) {
        pageable = PageRequest.of(pageable.getPageNumber(), pageable.getPageSize());
        return new ResponseEntity<>(
                ResponseUtil.successResponse(
                        creditService.getCreditsByClientAndStatus(clientId, CreditStatus.SETTLED, pageable)),
                HttpStatus.OK);
    }

    @GetMapping(value = "pending/by-client/{clientId}")
    public ResponseEntity<Response> getPendingCreditsByClient(@PathVariable Long clientId, Pageable pageable) {
        pageable = PageRequest.of(pageable.getPageNumber(), pageable.getPageSize());
        return new ResponseEntity<>(ResponseUtil.successResponse(creditService.getCreditsByClientAndStatusIn(clientId,
                List.of(CreditStatus.CREATED, CreditStatus.VALIDATED), pageable)), HttpStatus.OK);
    }



    @GetMapping(value = "{creditId}/articles")
    public ResponseEntity<Response> getCreditArticles(@PathVariable Long creditId) {
        formerPortfolioService.assertFullCredit(creditId);
        return new ResponseEntity<>(
                ResponseUtil.successResponse(creditArticlesService.getRepository().findByCredit_id(creditId)),
                HttpStatus.OK);
    }

    @PostMapping(value = "{id}/change-collector")
    @PreAuthorize("hasAuthority('" + UserPermissionConstant.ASSIGN_CREDIT_COLLECTOR + "')")
    public ResponseEntity<Response> changeCollector(@PathVariable Long id, @RequestBody @Valid ChangeCollectorDto dto) {
        return new ResponseEntity<>(
                ResponseUtil.successResponse(creditService.changeCollector(id, dto.getNewCollector())), HttpStatus.OK);
    }

    @PostMapping("/bulk-change-collector")
    @PreAuthorize("hasAuthority('" + UserPermissionConstant.ASSIGN_CREDIT_COLLECTOR + "')")
    public ResponseEntity<Response> bulkChangeCollector(@RequestBody @Valid BulkChangeCollectorDto dto) {
        creditService.bulkChangeCollector(dto);
        return new ResponseEntity<>(ResponseUtil.successResponse(true), HttpStatus.OK);
    }

    @PatchMapping(value = "{id}/carnet-verification")
    @PreAuthorize("hasAnyRole('" + UserPermissionConstant.CREDIT_CARNET_VERIFY + "', '" + UserPermissionConstant.ADMIN + "')")
    public ResponseEntity<Response> setCarnetVerification(
            @PathVariable Long id,
            @RequestBody @Valid CreditCarnetVerificationDto dto) {
        return new ResponseEntity<>(
                ResponseUtil.successResponse(creditCarnetVerificationService.setVerified(id, dto.getVerified())),
                HttpStatus.OK);
    }

    @PostMapping("/carnet-verifications")
    @PreAuthorize("hasAnyRole('" + UserPermissionConstant.CREDIT_CARNET_VERIFY + "', '" + UserPermissionConstant.ADMIN + "')")
    public ResponseEntity<Response> bulkSetCarnetVerification(
            @RequestBody @Valid BulkCreditCarnetVerificationDto dto) {
        return new ResponseEntity<>(
                ResponseUtil.successResponse(
                        creditCarnetVerificationService.bulkSet(dto.getCreditIds(), dto.getVerified())),
                HttpStatus.OK);
    }

    @PostMapping(value = "{id}/field-controls")
    @PreAuthorize("hasAnyRole('RECOVERY_MANAGER', 'MANAGER', 'ADMIN')")
    public ResponseEntity<Response> createFieldControl(@PathVariable Long id,
                                                       @RequestBody @Valid CreateCreditFieldControlDto dto) {
        return new ResponseEntity<>(ResponseUtil.successResponse(creditFieldControlService.create(id, dto)),
                HttpStatus.CREATED);
    }

    @GetMapping(value = "{id}/field-controls/latest")
    public ResponseEntity<Response> getLatestFieldControl(@PathVariable Long id) {
        formerPortfolioService.assertFullCredit(id);
        return new ResponseEntity<>(ResponseUtil.successResponse(creditFieldControlService.getLatest(id)),
                HttpStatus.OK);
    }

    @GetMapping(value = "{id}/field-controls")
    public ResponseEntity<Response> getFieldControlHistory(@PathVariable Long id) {
        formerPortfolioService.assertFullCredit(id);
        return new ResponseEntity<>(ResponseUtil.successResponse(creditFieldControlService.getHistory(id)),
                HttpStatus.OK);
    }

    @GetMapping(value = "{id}/collector-history")
    public ResponseEntity<Response> getCollectorHistory(@PathVariable Long id) {
        formerPortfolioService.assertFullCredit(id);
        return new ResponseEntity<>(ResponseUtil.successResponse(creditService.getCollectorHistory(id)), HttpStatus.OK);
    }

    private Object readCreditTimelines(Long creditId) {
        FormerPortfolioCreditPort.AccessLevel access = formerPortfolioService.decideCredit(creditId);
        if (access == FormerPortfolioCreditPort.AccessLevel.DENIED) {
            throw new CustomValidationException(formerPortfolioService.deniedMessage());
        }
        if (access == FormerPortfolioCreditPort.AccessLevel.FORMER) {
            return formerPortfolioService.ownCreditTimelines(creditId);
        }
        return creditTimelineService.getAllByCredit(creditId);
    }

    @GetMapping(value = "articles/details/{stockItemId}")
    public ResponseEntity<Response> getCreditArticleDetails(@PathVariable Long stockItemId) {
        return new ResponseEntity<>(
                ResponseUtil.successResponse(creditArticlesService.getDetailsByStockItemId(stockItemId)),
                HttpStatus.OK);
    }
}
