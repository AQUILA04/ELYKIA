package com.optimize.elykia.ai.application;

import com.optimize.common.securities.models.User;
import com.optimize.common.securities.security.agency.AgencyContext;
import com.optimize.common.securities.security.agency.AgencyProfils;
import com.optimize.common.securities.security.services.UserService;
import com.optimize.elykia.ai.domain.AiUserContext;
import com.optimize.elykia.shared.security.UserProfilConstant;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.LocalDate;
import java.util.Collections;
import java.util.Set;
import java.util.stream.Collectors;

@Component
@RequiredArgsConstructor
public class AiUserContextBuilder {

    private final UserService userService;
    private final Clock clock;

    public AiUserContext build() {
        User user = userService.getCurrentUser();
        String profil = user.getProfilName() != null ? user.getProfilName() : "";
        boolean collectorScoped = user.is(UserProfilConstant.PROMOTER);
        boolean agencyScoped = AgencyProfils.isTerrain(profil);
        Long agencyId = AgencyContext.getCurrentAgencyId();
        if (agencyId == null && user.getUserAccount() != null) {
            agencyId = user.getUserAccount().getCurrentAgencyId();
        }
        return AiUserContext.builder()
                .userId(user.getId())
                .username(user.getUsername())
                .profil(profil)
                .roles(resolveAuthorities())
                .today(LocalDate.now(clock))
                .collectorScoped(collectorScoped)
                .agencyId(agencyId)
                .agencyScoped(agencyScoped)
                .build();
    }

    private static Set<String> resolveAuthorities() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || auth.getAuthorities() == null) {
            return Collections.emptySet();
        }
        return auth.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .collect(Collectors.toUnmodifiableSet());
    }
}
