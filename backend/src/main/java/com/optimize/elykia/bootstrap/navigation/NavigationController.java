package com.optimize.elykia.bootstrap.navigation;

import com.optimize.common.entities.util.Response;
import com.optimize.common.entities.util.ResponseUtil;
import com.optimize.common.securities.security.agency.AgencyContext;
import com.optimize.elykia.shared.navigation.NavigationContracts;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/v1/navigation")
@RequiredArgsConstructor
public class NavigationController {

    private final NavigationAggregatorService aggregatorService;

    @GetMapping("/attention")
    public ResponseEntity<Response> getAttentionPoints(Authentication authentication) {
        NavigationContracts.NavigationUserContext ctx = buildContext(authentication);
        List<NavigationContracts.AttentionPointDto> points = aggregatorService.getAttentionPoints(ctx);
        return ResponseEntity.ok(ResponseUtil.successResponse(points));
    }

    @GetMapping("/badges")
    public ResponseEntity<Response> getBadges(Authentication authentication) {
        NavigationContracts.NavigationUserContext ctx = buildContext(authentication);
        Map<String, Long> badges = aggregatorService.getBadges(ctx);
        return ResponseEntity.ok(ResponseUtil.successResponse(badges));
    }

    private static NavigationContracts.NavigationUserContext buildContext(Authentication authentication) {
        String username = authentication != null ? authentication.getName() : null;
        Set<String> authorities = authentication == null
                ? Set.of()
                : authentication.getAuthorities().stream()
                        .map(GrantedAuthority::getAuthority)
                        .collect(Collectors.toUnmodifiableSet());
        return new NavigationContracts.NavigationUserContext(
                username,
                AgencyContext.getCurrentAgencyId(),
                authorities
        );
    }
}
