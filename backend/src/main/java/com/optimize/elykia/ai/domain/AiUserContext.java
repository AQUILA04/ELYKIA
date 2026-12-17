package com.optimize.elykia.ai.domain;

import lombok.Builder;
import lombok.Getter;

import java.time.LocalDate;
import java.util.Collections;
import java.util.Set;

@Getter
@Builder
public class AiUserContext {
    private Long userId;
    private String username;
    private String profil;
    @Builder.Default
    private Set<String> roles = Collections.emptySet();
    private LocalDate today;
    private boolean collectorScoped;
    private Long agencyId;
    private boolean agencyScoped;

    public boolean hasPermission(String permission) {
        return roles != null && permission != null && roles.contains(permission);
    }

    public boolean hasAnyPermission(Set<String> permissions) {
        if (roles == null || permissions == null || permissions.isEmpty()) {
            return false;
        }
        return roles.stream().anyMatch(permissions::contains);
    }

    public boolean isAdmin() {
        return "ADMIN".equals(profil) || "SUPER_ADMIN".equals(profil)
                || hasPermission("ROLE_ADMIN") || hasPermission("ROLE_SUPER_ADMIN");
    }
}
