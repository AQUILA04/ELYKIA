package com.optimize.elykia.tontine.application;

import org.junit.jupiter.api.Test;
import org.thymeleaf.context.Context;
import org.thymeleaf.spring6.SpringTemplateEngine;
import org.thymeleaf.templatemode.TemplateMode;
import org.thymeleaf.templateresolver.ClassLoaderTemplateResolver;

import java.lang.reflect.RecordComponent;
import java.util.Arrays;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/** V2-K8 : ce qui est remis au client montre le solde net, jamais la part société ni le total cotisé. */
class TontineClientDocumentsHideSocietyShareTest {

    @Test
    void collectionReceiptHasNoSocietyShareLine() {
        ClassLoaderTemplateResolver resolver = new ClassLoaderTemplateResolver();
        resolver.setPrefix("templates/");
        resolver.setSuffix(".html");
        resolver.setTemplateMode(TemplateMode.HTML);
        resolver.setCharacterEncoding("UTF-8");
        SpringTemplateEngine engine = new SpringTemplateEngine();
        engine.setTemplateResolver(resolver);

        String html = engine.process("tontine-collection-receipt", new Context());

        assertThat(html).containsIgnoringCase("Montant encaissé").doesNotContainIgnoringCase("part société");
    }

    /** Total cotisé et solde net côte à côte donnent la part société par différence : seul le net sort. */
    @Test
    void clientTemplatesUseNeitherTheShareNorTheNetBalance() throws java.io.IOException {
        for (String name : java.util.List.of("tontine-collection-receipt", "tontine-order-receipt",
                "tontine-member-details-export")) {
            try (var stream = getClass().getResourceAsStream("/templates/" + name + ".html")) {
                String template = new String(stream.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
                assertThat(template).as(name).doesNotContainIgnoringCase("part société")
                        .doesNotContain("societyShare", "totalContribution", "memberTotal", "collectionsTotal",
                                "Total cotisé", "Total contribué")
                        .containsIgnoringCase("Solde net");
            }
        }
    }

    @Test
    void customerApiExposesNeitherTheShareNorTheTotalContributed() {
        Stream.of(com.optimize.elykia.customer.web.dto.CustomerTontineContributionSummaryDto.class,
                        com.optimize.elykia.customer.web.dto.CustomerTontineContributionDetailDto.class,
                        com.optimize.elykia.customer.web.dto.CustomerTontinePackProgressDto.class,
                        com.optimize.elykia.customer.web.dto.CustomerTontinePaymentDto.class,
                        com.optimize.elykia.customer.web.dto.CustomerTontineMonthlySummaryDto.class,
                        com.optimize.elykia.tontine.web.dto.TontineMemberDetailsExportPdfDto.class,
                        com.optimize.elykia.tontine.web.dto.TontineMemberDetailsExportPdfDto.TontineCollectionExportRowDto.class)
                .flatMap(type -> Arrays.stream(type.getDeclaredFields()))
                .map(java.lang.reflect.Field::getName)
                .forEach(name -> assertThat(name.toLowerCase())
                        .doesNotContain("society", "totalcontribution"));
    }

    @Test
    void clientStatementCarriesNoSocietyShareField() {
        Stream.of(TontineMembershipRequestService.MemberStatementItem.class,
                        TontineMembershipRequestService.CollectionStatementLine.class)
                .flatMap(type -> Arrays.stream(type.getRecordComponents()))
                .map(RecordComponent::getName)
                .forEach(name -> assertThat(name.toLowerCase()).doesNotContain("society", "totalcontribution"));
    }
}
