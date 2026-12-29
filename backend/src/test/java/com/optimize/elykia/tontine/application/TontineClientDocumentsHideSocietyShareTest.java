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

/** V2-K8 : ce qui est remis au client ne montre jamais la part société. */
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

    @Test
    void clientStatementCarriesNoSocietyShareField() {
        Stream.of(TontineMembershipRequestService.MemberStatementItem.class,
                        TontineMembershipRequestService.CollectionStatementLine.class)
                .flatMap(type -> Arrays.stream(type.getRecordComponents()))
                .map(RecordComponent::getName)
                .forEach(name -> assertThat(name).doesNotContainIgnoringCase("society"));
    }
}
