package com.optimize.common.securities.security.oauth2;

import com.optimize.common.securities.security.facade.SecurityBrandingProvider;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

/**
 * Contrôleur de la page de connexion OAuth2 du serveur d'autorisation embarqué ({@code /oauth2/login}).
 */
@Controller
@ConditionalOnExpression(
        "!'JWT'.equalsIgnoreCase('${security.auth.mode:HYBRID}') " +
        "and 'EMBEDDED'.equalsIgnoreCase('${security.auth.oauth2.provider:EMBEDDED}')"
)
public class EmbeddedOAuth2LoginController {

    private final ObjectProvider<SecurityBrandingProvider> brandingProvider;

    public EmbeddedOAuth2LoginController(ObjectProvider<SecurityBrandingProvider> brandingProvider) {
        this.brandingProvider = brandingProvider;
    }

    @GetMapping("/oauth2/login")
    public String loginPage(
            @RequestParam(value = "error", required = false) String error,
            @RequestParam(value = "logout", required = false) String logout,
            Model model) {
        SecurityBrandingProvider.BrandingSnapshot branding = brandingProvider.getIfAvailable() != null
                ? brandingProvider.getIfAvailable().currentBranding()
                : SecurityBrandingProvider.BrandingSnapshot.defaultBranding();

        model.addAttribute("companyName", branding.companyName());
        model.addAttribute("primaryColor", branding.primaryColor());
        model.addAttribute("accentColor", branding.accentColor());
        model.addAttribute("logoUrl", branding.logoUrl());
        model.addAttribute("hasError", error != null);
        model.addAttribute("hasLogout", logout != null);
        return "oauth2/login";
    }
}
