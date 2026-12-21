package com.optimize.elykia.company.application;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.io.InputStream;
import java.util.Optional;

/**
 * Loads optional company-pack color defaults from the classpath
 * ({@code company-packs/<slug>.json}). Unknown slugs keep the ELYKIA palette.
 */
@Component
@Slf4j
public class CompanyPackCatalog {

    public record PackColors(
            String primaryColor,
            String secondaryColor,
            String accentColor,
            String sidebarBgColor,
            String sidebarTextColor,
            String backgroundColor
    ) {
    }

    private final String companySlug;
    private final ObjectMapper objectMapper;

    public CompanyPackCatalog(
            @Value("${elykia.company.slug:}") String companySlug,
            ObjectMapper objectMapper) {
        this.companySlug = companySlug == null ? "" : companySlug.trim();
        this.objectMapper = objectMapper;
    }

    public String companySlug() {
        return companySlug;
    }

    public Optional<PackColors> currentPackColors() {
        if (!StringUtils.hasText(companySlug)) {
            return Optional.empty();
        }
        ClassPathResource resource = new ClassPathResource("company-packs/" + companySlug + ".json");
        if (!resource.exists()) {
            log.info("No company pack colors for slug={}", companySlug);
            return Optional.empty();
        }
        try (InputStream in = resource.getInputStream()) {
            JsonNode root = objectMapper.readTree(in);
            return Optional.of(new PackColors(
                    text(root, "primaryColor"),
                    text(root, "secondaryColor"),
                    text(root, "accentColor"),
                    text(root, "sidebarBgColor"),
                    text(root, "sidebarTextColor"),
                    text(root, "backgroundColor")
            ));
        } catch (Exception ex) {
            log.warn("Unable to read company pack colors for slug={}: {}", companySlug, ex.getMessage());
            return Optional.empty();
        }
    }

    private static String text(JsonNode root, String field) {
        JsonNode node = root.get(field);
        return node == null || node.isNull() ? null : node.asText();
    }
}
