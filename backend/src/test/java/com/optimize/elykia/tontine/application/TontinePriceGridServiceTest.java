package com.optimize.elykia.tontine.application;

import com.optimize.elykia.inventory.domain.SalePackMode;
import com.optimize.elykia.sale.web.dto.SaleLineQuote;
import com.optimize.elykia.tontine.domain.TontineArticlePrice;
import com.optimize.elykia.tontine.infrastructure.persistence.TontineArticlePriceRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TontinePriceGridServiceTest {

    @Mock private TontineArticlePriceRepository repository;

    private static SaleLineQuote unitQuote() {
        // Devis du crédit : 3 unités à 1 000 F, coût FIFO 1 800 F.
        return SaleLineQuote.builder().mode(SalePackMode.UNIT).unitQuantity(3)
                .packPrice(1000).lineAmount(3000).linePurchaseAmount(1800).lineMargin(1200).build();
    }

    private static TontineArticlePrice price(String unit, String packMode, String packPrice) {
        TontineArticlePrice p = new TontineArticlePrice();
        p.setArticleId(5L);
        p.setUnitPrice(new BigDecimal(unit));
        p.setPackMode(packMode);
        p.setPackPrice(packPrice != null ? new BigDecimal(packPrice) : null);
        return p;
    }

    @Test
    void agencyPriceReplacesCreditPriceAndKeepsFifoCost() {
        when(repository.findFirstByArticleIdAndAgencyIdAndActiveTrueOrderByUpdatedAtDesc(5L, 2L))
                .thenReturn(Optional.of(price("1200", null, null)));

        SaleLineQuote repriced = new TontinePriceGridService(repository).apply(unitQuote(), 5L, 2L);

        assertThat(repriced.getPackPrice()).isEqualTo(1200.0);
        assertThat(repriced.getLineAmount()).isEqualTo(3600.0);
        assertThat(repriced.getLinePurchaseAmount()).isEqualTo(1800.0);
        assertThat(repriced.getLineMargin()).isEqualTo(1800.0);
        verify(repository, never()).findFirstByArticleIdAndAgencyIdIsNullAndActiveTrueOrderByUpdatedAtDesc(5L);
    }

    @Test
    void fallsBackToCommonPriceThenToCreditQuote() {
        TontinePriceGridService service = new TontinePriceGridService(repository);
        when(repository.findFirstByArticleIdAndAgencyIdAndActiveTrueOrderByUpdatedAtDesc(5L, 2L)).thenReturn(Optional.empty());
        when(repository.findFirstByArticleIdAndAgencyIdIsNullAndActiveTrueOrderByUpdatedAtDesc(5L))
                .thenReturn(Optional.of(price("1100", null, null)), Optional.empty());

        assertThat(service.apply(unitQuote(), 5L, 2L).getLineAmount()).isEqualTo(3300.0);
        SaleLineQuote original = unitQuote();
        assertThat(service.apply(original, 5L, 2L)).isSameAs(original);
    }

    @Test
    void packUsesGridPackPriceWhenModeMatchesOtherwiseUnitTimesPack() {
        SaleLineQuote wholesale = SaleLineQuote.builder().mode(SalePackMode.WHOLESALE).unitQuantity(24)
                .packCount(2).unitsPerPack(12).packPrice(11000).lineAmount(22000).linePurchaseAmount(18000).build();

        SaleLineQuote withPack = TontinePriceGridService.reprice(wholesale, price("1000", "WHOLESALE", "11500"));
        assertThat(withPack.getLineAmount()).isEqualTo(23000.0);

        SaleLineQuote withoutPack = TontinePriceGridService.reprice(wholesale, price("1000", "HALF_WHOLESALE", "6000"));
        assertThat(withoutPack.getPackPrice()).isEqualTo(12000.0);
        assertThat(withoutPack.getLineAmount()).isEqualTo(24000.0);
        assertThat(withoutPack.getLineMargin()).isEqualTo(6000.0);
    }

    @Test
    void listApplicablePricesPrefersAgencyThenCommonAndIgnoresOtherAgency() {
        TontineArticlePrice common = price("1000", null, null);
        common.setAgencyId(null);
        TontineArticlePrice agency = price("1200", null, null);
        agency.setAgencyId(2L);
        TontineArticlePrice other = price("900", null, null);
        other.setArticleId(8L);
        other.setAgencyId(9L);
        when(repository.findByActiveTrueOrderByArticleIdAsc()).thenReturn(java.util.List.of(common, agency, other));

        var rows = new TontinePriceGridService(repository).listApplicablePrices(2L);

        assertThat(rows).hasSize(1);
        assertThat(rows.get(0).getUnitPrice()).isEqualByComparingTo("1200");
        assertThat(rows.get(0).getAgencyId()).isEqualTo(2L);
    }
}
