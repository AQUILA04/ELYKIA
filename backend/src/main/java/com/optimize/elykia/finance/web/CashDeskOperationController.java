package com.optimize.elykia.finance.web;

import com.optimize.common.entities.util.Response;
import com.optimize.common.entities.util.ResponseUtil;
import com.optimize.elykia.finance.api.CashDeskDailyOperationPdfPort;
import com.optimize.elykia.finance.web.dto.TicketingDto;
import com.optimize.elykia.finance.application.DailyAccountancyService;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.InputStreamResource;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

/**
 * @deprecated plus d'ouverture de caisse. Le registre est {@code /api/v2/finance/commercial-days}.
 */
@Deprecated(since = "2.27.0", forRemoval = true)
@RestController
@RequiredArgsConstructor
@RequestMapping("api/v1/cash-desks")
@SecurityRequirement(name = "bearerAuth")
@Slf4j
@Tag(name = "API de gestion de caisse")
@CrossOrigin
public class CashDeskOperationController {
    private final DailyAccountancyService dailyAccountancyService;
    private final CashDeskDailyOperationPdfPort cashDeskDailyOperationPdfPort;

    @GetMapping(value = "open")
    public ResponseEntity<Response> openCashDesk() {
        return new ResponseEntity<>(ResponseUtil.successResponse(dailyAccountancyService.initPromoterDailyAccountancy()), HttpStatus.OK);
    }

    @GetMapping(value = "is-opened")
    public ResponseEntity<Response> isOpenCAshDesk() {
        return new ResponseEntity<>(ResponseUtil.successResponse(dailyAccountancyService.isOpenCashDesk()), HttpStatus.OK);
    }

    @GetMapping(value = "print-daily-operation/pdf/{username}" )
    public Resource generateDailyOperationPdf(@PathVariable String username) throws Exception {
        return new InputStreamResource(cashDeskDailyOperationPdfPort.printDailyOperationPdf());
    }

    @PatchMapping(value = "ticketing")
    public ResponseEntity<Response> ticketing(@RequestBody @Valid TicketingDto ticketingDto) {
        return new ResponseEntity<>(ResponseUtil.successResponse(dailyAccountancyService.ticketing(ticketingDto)), HttpStatus.OK);
    }

    @GetMapping(value = "close")
    public ResponseEntity<Response> closeCashDesk() {
        return new ResponseEntity<>(ResponseUtil.successResponse(dailyAccountancyService.closeCashDesk()), HttpStatus.OK);
    }
}
