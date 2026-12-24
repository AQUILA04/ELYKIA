package com.optimize.elykia.inventory.web;

import com.optimize.common.entities.util.ResponseUtil;
import com.optimize.elykia.inventory.application.ArticleSubstituteService;
import com.optimize.elykia.shared.security.UserPermissionConstant;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/articles/{articleId}/substitutes")
@RequiredArgsConstructor
@CrossOrigin
public class ArticleSubstituteController {

    private final ArticleSubstituteService substituteService;

    @GetMapping
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<?> listAvailable(
            @PathVariable Long articleId,
            @RequestParam(required = false, defaultValue = "WAREHOUSE") String channel,
            @RequestParam(required = false) String commercial,
            @RequestParam(required = false, defaultValue = "1") Integer quantity) {
        return ResponseEntity.ok(ResponseUtil.successResponse(
                substituteService.findAvailableSubstitutes(articleId, channel, commercial, quantity)));
    }

    @GetMapping("/configured")
    @PreAuthorize("hasAnyAuthority('" + UserPermissionConstant.EDIT_ARTICLE + "', '" + UserPermissionConstant.ADMIN + "')")
    public ResponseEntity<?> listConfigured(@PathVariable Long articleId) {
        return ResponseEntity.ok(ResponseUtil.successResponse(substituteService.listConfigured(articleId)));
    }

    @GetMapping("/candidates")
    @PreAuthorize("hasAnyAuthority('" + UserPermissionConstant.EDIT_ARTICLE + "', '" + UserPermissionConstant.ADMIN + "')")
    public ResponseEntity<?> listCandidates(@PathVariable Long articleId) {
        return ResponseEntity.ok(ResponseUtil.successResponse(substituteService.listSameTypeCandidates(articleId)));
    }

    @PutMapping
    @PreAuthorize("hasAnyAuthority('" + UserPermissionConstant.EDIT_ARTICLE + "', '" + UserPermissionConstant.ADMIN + "')")
    public ResponseEntity<?> replace(
            @PathVariable Long articleId,
            @RequestBody ReplaceSubstitutesRequest request) {
        List<Long> ids = request != null ? request.getSubstituteArticleIds() : List.of();
        return ResponseEntity.ok(ResponseUtil.successResponse(
                substituteService.replaceSubstitutes(articleId, ids)));
    }

    @Data
    public static class ReplaceSubstitutesRequest {
        private List<Long> substituteArticleIds;
    }
}
