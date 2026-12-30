package com.optimize.elykia.carnet.web;

import com.optimize.elykia.carnet.web.dto.CarnetEcartBulkResultDto;
import com.optimize.elykia.carnet.web.dto.CarnetEcartItemDto;
import com.optimize.elykia.carnet.web.dto.CarnetEcartKeysRequest;
import com.optimize.elykia.carnet.web.dto.CarnetEcartOutcomeDto;
import com.optimize.elykia.shared.carnet.CarnetEcartDomain;
import com.optimize.elykia.carnet.application.CarnetEcartDecisionService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/carnet-ecarts")
@CrossOrigin
@RequiredArgsConstructor
public class CarnetEcartController {

    private final CarnetEcartDecisionService decisionService;

    @GetMapping
    @PreAuthorize("hasAnyRole('PROMOTER','RECOVERY_MANAGER','GESTIONNAIRE','ADMIN','SUPER_ADMIN','ROOT') or @recoveryReportAccess.canWork()")
    public ResponseEntity<List<CarnetEcartItemDto>> list(
            @RequestParam(required = false, defaultValue = "PENDING") String queue,
            @RequestParam(required = false) CarnetEcartDomain domain,
            @RequestParam(required = false) String commercial) {
        return ResponseEntity.ok(decisionService.list(queue, domain, commercial));
    }

    @PostMapping("/accept")
    @PreAuthorize("hasAnyRole('PROMOTER','GESTIONNAIRE','ADMIN','SUPER_ADMIN','ROOT')")
    public ResponseEntity<CarnetEcartBulkResultDto> accept(@RequestBody CarnetEcartKeysRequest request) {
        return ResponseEntity.ok(decisionService.accept(request != null ? request.getKeys() : null));
    }

    @PostMapping("/reject")
    @PreAuthorize("hasAnyRole('PROMOTER','GESTIONNAIRE','ADMIN','SUPER_ADMIN','ROOT')")
    public ResponseEntity<CarnetEcartBulkResultDto> reject(@RequestBody CarnetEcartKeysRequest request) {
        return ResponseEntity.ok(decisionService.reject(
                request != null ? request.getKeys() : null,
                request != null ? request.getNote() : null));
    }

    @PostMapping("/{decisionId}/escalate")
    @PreAuthorize("hasAnyRole('RECOVERY_MANAGER','GESTIONNAIRE','ADMIN','SUPER_ADMIN','ROOT') or @recoveryReportAccess.canWork()")
    public ResponseEntity<CarnetEcartOutcomeDto> escalate(
            @PathVariable Long decisionId,
            @RequestBody(required = false) CarnetEcartKeysRequest request) {
        return ResponseEntity.ok(decisionService.escalate(
                decisionId,
                request != null ? request.getNote() : null));
    }

    @PostMapping("/{decisionId}/revert")
    @PreAuthorize("hasAnyRole('ADMIN','SUPER_ADMIN','ROOT')")
    public ResponseEntity<CarnetEcartOutcomeDto> revert(@PathVariable Long decisionId) {
        return ResponseEntity.ok(decisionService.revert(decisionId));
    }
}
