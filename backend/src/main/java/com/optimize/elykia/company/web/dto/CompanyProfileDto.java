package com.optimize.elykia.company.web.dto;

import com.optimize.elykia.company.domain.CompanyProfile;

import java.time.LocalDateTime;

public record CompanyProfileDto(
        String companyName,
        String shortName,
        String tagline,
        String address,
        String phone,
        String email,
        String website,
        String taxId,
        String primaryColor,
        String secondaryColor,
        String accentColor,
        String sidebarBgColor,
        String sidebarTextColor,
        String backgroundColor,
        String fontSans,
        String fontMono,
        String radiusPreset,
        boolean hasLogo,
        String logoFilename,
        String logoUrl,
        boolean hasLogoMark,
        String logoMarkFilename,
        String logoMarkUrl,
        long themeVersion,
        LocalDateTime updatedAt,
        String updatedBy
) {
    public static CompanyProfileDto fromEntity(CompanyProfile entity) {
        long version = entity.getThemeVersion() != null ? entity.getThemeVersion() : 1L;
        boolean hasLogo = entity.hasLogo();
        String logoUrl = hasLogo ? "/api/public/company/logo?v=" + version : null;
        boolean hasLogoMark = entity.hasLogoMark();
        String logoMarkUrl = hasLogoMark ? "/api/public/company/logo-mark?v=" + version : null;
        return new CompanyProfileDto(
                entity.getCompanyName(),
                entity.getShortName(),
                entity.getTagline(),
                entity.getAddress(),
                entity.getPhone(),
                entity.getEmail(),
                entity.getWebsite(),
                entity.getTaxId(),
                entity.getPrimaryColor(),
                entity.getSecondaryColor(),
                entity.getAccentColor(),
                entity.getSidebarBgColor(),
                entity.getSidebarTextColor(),
                entity.getBackgroundColor(),
                entity.getFontSans() != null ? entity.getFontSans() : CompanyProfile.DEFAULT_FONT_SANS,
                entity.getFontMono() != null ? entity.getFontMono() : CompanyProfile.DEFAULT_FONT_MONO,
                entity.getRadiusPreset() != null ? entity.getRadiusPreset() : CompanyProfile.DEFAULT_RADIUS_PRESET,
                hasLogo,
                hasLogo ? entity.getLogoFilename() : null,
                logoUrl,
                hasLogoMark,
                hasLogoMark ? entity.getLogoMarkFilename() : null,
                logoMarkUrl,
                version,
                entity.getUpdatedAt(),
                entity.getUpdatedBy()
        );
    }

    public String etag() {
        return "\"company-v" + themeVersion + "\"";
    }
}
