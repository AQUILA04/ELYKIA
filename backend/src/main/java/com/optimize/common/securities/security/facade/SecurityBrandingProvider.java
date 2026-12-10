package com.optimize.common.securities.security.facade;

/**
 * Port SPI optionnel permettant au module {@code company} de fournir les couleurs/nom
 * pour la page de connexion OAuth2 embarquée sans créer de dépendance de {@code securities} vers {@code company}.
 */
public interface SecurityBrandingProvider {

    BrandingSnapshot currentBranding();

    record BrandingSnapshot(
            String companyName,
            String primaryColor,
            String accentColor,
            String logoUrl
    ) {
        public static BrandingSnapshot defaultBranding() {
            return new BrandingSnapshot("ELYKIA", "#0a2472", "#0d9488", null);
        }
    }
}
