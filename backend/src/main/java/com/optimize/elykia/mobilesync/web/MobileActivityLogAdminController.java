package com.optimize.elykia.mobilesync.web;

import com.optimize.common.entities.util.ResponseUtil;
import com.optimize.common.securities.security.agency.AgencyContext;
import com.optimize.common.securities.security.services.UserDetailsImpl;
import com.optimize.elykia.mobilesync.application.MobileActivityLogService;
import com.optimize.elykia.mobilesync.web.dto.MobileActivityLogDto;
import com.optimize.elykia.mobilesync.web.dto.MobileActivityLogSearchCriteria;
import com.optimize.elykia.mobilesync.web.dto.MobileActivityLogSummaryDto;
import com.optimize.elykia.shared.security.UserPermissionConstant;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.List;

@RestController
@RequestMapping("/api/v1/mobile-activity-logs")
@RequiredArgsConstructor
@PreAuthorize("hasAuthority('" + UserPermissionConstant.AUDIT + "')")
@Tag(name = "Mobile Activity Audit Admin", description = "Consultation et statistiques d'audit de l'application mobile terrain")
public class MobileActivityLogAdminController {

    private final MobileActivityLogService activityLogService;

    @GetMapping
    @Operation(summary = "Recherche paginée dans le journal d'activité mobile")
    public ResponseEntity<?> search(
            @ModelAttribute MobileActivityLogSearchCriteria criteria,
            @PageableDefault(size = 50, sort = "occurredAt", direction = Sort.Direction.DESC) Pageable pageable) {
        criteria.setAgencyId(resolveEffectiveAgencyId(criteria.getAgencyId()));
        Page<MobileActivityLogDto> page = activityLogService.search(criteria, pageable);
        return ResponseEntity.ok(ResponseUtil.successResponse(page));
    }

    @GetMapping("/summary")
    @Operation(summary = "Synthèse KPI du journal d'activité mobile")
    public ResponseEntity<?> summary(@ModelAttribute MobileActivityLogSearchCriteria criteria) {
        criteria.setAgencyId(resolveEffectiveAgencyId(criteria.getAgencyId()));
        MobileActivityLogSummaryDto summary = activityLogService.summarize(criteria);
        return ResponseEntity.ok(ResponseUtil.successResponse(summary));
    }

    @GetMapping("/sessions/{sessionId}")
    @Operation(summary = "Timeline chronologique complète d'une session terrain mobile")
    public ResponseEntity<?> sessionTimeline(
            @PathVariable String sessionId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to,
            @RequestParam(required = false, defaultValue = "500") int limit) {
        Long enforcedAgencyId = resolveEffectiveAgencyId(null);
        List<MobileActivityLogDto> timeline = activityLogService.sessionTimeline(
                sessionId, enforcedAgencyId, from, to, limit);
        return ResponseEntity.ok(ResponseUtil.successResponse(timeline));
    }

    private Long resolveEffectiveAgencyId(Long requestedAgencyId) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof UserDetailsImpl user && user.getAgencyId() != null) {
            return user.getAgencyId();
        }
        return requestedAgencyId != null ? requestedAgencyId : AgencyContext.getCurrentAgencyId();
    }
}
