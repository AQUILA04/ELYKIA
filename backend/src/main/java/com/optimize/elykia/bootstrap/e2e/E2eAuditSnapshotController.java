package com.optimize.elykia.bootstrap.e2e;

import org.springframework.context.annotation.Profile;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@Profile("e2e-system")
@RequestMapping("/api/e2e-control/audit")
public class E2eAuditSnapshotController {

    private final E2eAuditSnapshotService snapshotService;

    public E2eAuditSnapshotController(E2eAuditSnapshotService snapshotService) {
        this.snapshotService = snapshotService;
    }

    @GetMapping("/stock")
    public Map<String, Object> stock(
            @RequestParam Long agencyId,
            @RequestParam Long articleId,
            @RequestParam(required = false) String commercialUsername,
            @RequestParam(required = false, defaultValue = "CREDIT") String activityType) {
        return snapshotService.snapshotStock(agencyId, commercialUsername, articleId, activityType);
    }

    @GetMapping("/sale")
    public Map<String, Object> sale(
            @RequestParam(required = false) Long creditId,
            @RequestParam(required = false) Long clientId,
            @RequestParam(required = false) String commercialUsername,
            @RequestParam(required = false) Long agencyId) {
        return snapshotService.snapshotSale(creditId, clientId, commercialUsername, agencyId);
    }

    @GetMapping("/tontine")
    public Map<String, Object> tontine(
            @RequestParam(required = false) Long sessionId,
            @RequestParam(required = false) Long memberId,
            @RequestParam(required = false) Long clientId,
            @RequestParam(required = false) Long packId) {
        return snapshotService.snapshotTontine(sessionId, memberId, clientId, packId);
    }

    @GetMapping("/finance")
    public Map<String, Object> finance(
            @RequestParam(required = false) Long agencyId,
            @RequestParam(required = false) String businessDate) {
        return snapshotService.snapshotFinance(agencyId, businessDate);
    }

    @GetMapping("/payroll")
    public Map<String, Object> payroll(
            @RequestParam(required = false) Long runId,
            @RequestParam(required = false) Long staffMemberId,
            @RequestParam(required = false) String commercialUsername) {
        return snapshotService.snapshotPayroll(runId, staffMemberId, commercialUsername);
    }

    @GetMapping("/client")
    public Map<String, Object> client(@RequestParam Long clientId) {
        return snapshotService.snapshotClient(clientId);
    }
}
