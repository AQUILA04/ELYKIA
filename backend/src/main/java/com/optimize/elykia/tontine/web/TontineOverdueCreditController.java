package com.optimize.elykia.tontine.web;

import com.optimize.common.entities.util.ResponseUtil;
import com.optimize.elykia.tontine.application.TontineOverdueCreditSettlementService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/tontines/members/{memberId}/overdue-credit-preview")
@RequiredArgsConstructor
@CrossOrigin
public class TontineOverdueCreditController {

    private final TontineOverdueCreditSettlementService settlementService;

    @GetMapping
    public ResponseEntity<?> preview(@PathVariable Long memberId) {
        return ResponseEntity.ok(ResponseUtil.successResponse(settlementService.previewForMember(memberId)));
    }
}
