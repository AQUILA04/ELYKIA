package com.optimize.elykia.tontine.web;

import com.optimize.common.entities.util.Response;
import com.optimize.common.entities.util.ResponseUtil;
import com.optimize.elykia.shared.security.UserPermissionConstant;
import com.optimize.elykia.tontine.application.board.TontineDeliveryBoardService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

@RestController
@RequiredArgsConstructor
@RequestMapping("api/v1/tontines/delivery-board")
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "Board de pilotage des livraisons tontine")
@CrossOrigin
@PreAuthorize("hasAnyAuthority('" + UserPermissionConstant.TONTINE_DELIVERY_BOARD + "', '" + UserPermissionConstant.ADMIN + "')")
public class TontineDeliveryBoardController {

    private final TontineDeliveryBoardService boardService;

    @GetMapping("/summary")
    @Operation(summary = "Indicateurs du board des livraisons tontine")
    public ResponseEntity<Response> summary(
            @RequestParam(required = false) Integer year,
            @RequestParam(required = false) String commercial,
            @RequestParam(required = false) String locality) {
        return new ResponseEntity<>(
                ResponseUtil.successResponse(boardService.summary(year, commercial, locality)), HttpStatus.OK);
    }

    @GetMapping("/members")
    @Operation(summary = "Membres du board, paginés")
    public ResponseEntity<Response> members(
            @RequestParam(required = false) Integer year,
            @RequestParam(required = false, defaultValue = "REMAINING") String stage,
            @RequestParam(required = false) String commercial,
            @RequestParam(required = false) String locality,
            @RequestParam(required = false) String search,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate plannedFrom,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate plannedTo,
            Pageable pageable) {
        return new ResponseEntity<>(
                ResponseUtil.successResponse(boardService.members(year, stage, commercial, locality, search,
                        plannedFrom, plannedTo, pageable)),
                HttpStatus.OK);
    }
}
