package com.optimize.elykia.finance.web;

import com.optimize.elykia.finance.web.dto.CashPeriodRemittanceDto;
import com.optimize.elykia.finance.web.dto.CashPeriodRemittanceRequest;
import com.optimize.elykia.finance.web.dto.CashPeriodRemittanceSummaryDto;
import com.optimize.elykia.finance.application.CashPeriodRemittanceService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.Collections;

@RestController
@RequestMapping("api/cash-period-remittances")
@RequiredArgsConstructor
@Deprecated(since = "2.29.0", forRemoval = true)
public class CashPeriodRemittanceController {

    private final CashPeriodRemittanceService remittanceService;

    @GetMapping("/summary")
    public ResponseEntity<CashPeriodRemittanceSummaryDto> getSummary(
            @RequestParam int year,
            @RequestParam int month,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate) {
        return ResponseEntity.ok(remittanceService.getSummary(year, month, startDate, endDate));
    }

    @PostMapping("/submit")
    public ResponseEntity<CashPeriodRemittanceDto> submit(@RequestBody CashPeriodRemittanceRequest request) {
        return ResponseEntity.ok(remittanceService.submitBySecretary(
                request.getYear(), request.getMonth(),
                request.getExpenseIds() != null ? request.getExpenseIds() : Collections.emptyList(),
                request.getStartDate(), request.getEndDate()));
    }

    @PostMapping("/{id}/acknowledge")
    public ResponseEntity<CashPeriodRemittanceDto> acknowledge(
            @PathVariable Long id,
            @RequestBody(required = false) CashPeriodRemittanceRequest request) {
        return ResponseEntity.ok(remittanceService.acknowledgeByManager(
                id, request != null ? request.getExpenseIds() : null));
    }

    @PostMapping("/initiate")
    public ResponseEntity<CashPeriodRemittanceDto> initiate(@RequestBody CashPeriodRemittanceRequest request) {
        return ResponseEntity.ok(remittanceService.initiateByManager(
                request.getYear(), request.getMonth(),
                request.getExpenseIds() != null ? request.getExpenseIds() : Collections.emptyList(),
                request.getStartDate(), request.getEndDate()));
    }

    @GetMapping
    public ResponseEntity<Page<CashPeriodRemittanceDto>> list(
            @PageableDefault(size = 10, sort = "id", direction = Sort.Direction.DESC) Pageable pageable) {
        return ResponseEntity.ok(remittanceService.list(pageable));
    }
}
