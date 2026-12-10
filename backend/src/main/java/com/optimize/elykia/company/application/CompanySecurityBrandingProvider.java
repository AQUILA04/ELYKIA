package com.optimize.elykia.company.application;

import com.optimize.common.securities.security.facade.SecurityBrandingProvider;
import com.optimize.elykia.company.web.dto.CompanyProfileDto;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

/**
 * Pont unidirectionnel {@code company -> securities} fournissant la charte graphique
 * de l'entreprise à la page de connexion OAuth2 embarquée ({@code /oauth2/login}).
 */
@Component
@RequiredArgsConstructor
public class CompanySecurityBrandingProvider implements SecurityBrandingProvider {

    private final CompanyProfileService companyProfileService;

    @Override
    public BrandingSnapshot currentBranding() {
        try {
            CompanyProfileDto profile = companyProfileService.getCurrentProfile();
            if (profile == null) {
                return BrandingSnapshot.defaultBranding();
            }
            String name = StringUtils.hasText(profile.companyName()) ? profile.companyName() : "ELYKIA";
            String primary = StringUtils.hasText(profile.primaryColor()) ? profile.primaryColor() : "#0a2472";
            String accent = StringUtils.hasText(profile.accentColor()) ? profile.accentColor() : "#0d9488";
            String logoUrl = profile.hasLogo()
                    ? "/api/public/company/logo?v=" + profile.themeVersion()
                    : null;
            return new BrandingSnapshot(name, primary, accent, logoUrl);
        } catch (Exception ex) {
            return BrandingSnapshot.defaultBranding();
        }
    }
}
