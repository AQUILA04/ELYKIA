package com.optimize.elykia.tontine.application;

import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.elykia.tontine.domain.*;
import com.optimize.elykia.tontine.infrastructure.persistence.TontineMemberPackChoiceRepository;
import com.optimize.elykia.tontine.infrastructure.persistence.TontineMemberPackRepository;
import com.optimize.elykia.tontine.infrastructure.persistence.TontinePackRepository;
import com.optimize.elykia.tontine.web.dto.TontinePackDtos;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/** Cas de la section 11 du plan des variantes : défauts, partiel, hors liste, multi-packs, après commande. */
@ExtendWith(MockitoExtension.class)
class TontinePackChoiceServiceTest {

    private static final long RIZIZIA = 10L;
    private static final long RIZ_LOCAL = 12L;
    private static final long MAGGI = 20L;
    private static final long ANGA = 21L;

    @Mock private TontineMemberPackChoiceRepository choiceRepository;
    @Mock private TontineMemberPackRepository memberPackRepository;
    @Mock private TontinePackRepository packRepository;

    private TontinePackChoiceService service;
    private final List<TontineMemberPackChoice> written = new ArrayList<>();

    @BeforeEach
    void setUp() {
        service = new TontinePackChoiceService(choiceRepository, memberPackRepository, packRepository,
                Clock.fixed(Instant.parse("2027-01-10T09:00:00Z"), ZoneOffset.UTC));
        lenient().when(choiceRepository.saveAll(any())).thenAnswer(call -> {
            List<TontineMemberPackChoice> rows = call.getArgument(0);
            written.addAll(rows);
            return rows;
        });
    }

    @Test
    void sansChoix_chaquePosteRecoitSonArticleParDefaut() {
        service.writeChoices(link(), pack(), null);

        assertEquals(List.of(RIZIZIA, MAGGI), chosenArticles());
        assertTrue(written.stream().noneMatch(TontineMemberPackChoice::isCustomized));
    }

    @Test
    void personnalisationPartielle_lesAutresPostesPrennentLeDefaut() {
        service.writeChoices(link(), pack(), List.of(choice(1L, RIZ_LOCAL)));

        assertEquals(List.of(RIZ_LOCAL, MAGGI), chosenArticles());
        assertTrue(written.get(0).isCustomized());
        assertFalse(written.get(1).isCustomized());
    }

    @Test
    void articleHorsListe_refuseSansRienEcrire() {
        CustomValidationException error = assertThrows(CustomValidationException.class,
                () -> service.writeChoices(link(), pack(), List.of(choice(1L, ANGA))));

        assertTrue(error.getMessage().contains("Riz"), error.getMessage());
        assertTrue(written.isEmpty());
    }

    @Test
    void posteDUnAutrePack_refuse() {
        assertThrows(CustomValidationException.class,
                () -> service.writeChoices(link(), pack(), List.of(choice(99L, RIZIZIA))));
    }

    @Test
    void packNonSuivi_refuse() {
        assertThrows(CustomValidationException.class, () -> service.assertChoicesTargetPacks(
                List.of(5L), List.of(new TontinePackDtos.PackChoiceRequest(6L, 1L, RIZIZIA))));
    }

    @Test
    void choixDUnAutrePackSuivi_ignorePourCePack() {
        service.writeChoices(link(), pack(), List.of(new TontinePackDtos.PackChoiceRequest(6L, 1L, ANGA)));

        assertEquals(List.of(RIZIZIA, MAGGI), chosenArticles());
    }

    @Test
    void apresCommande_modificationRefusee() {
        TontineMember member = new TontineMember();
        member.setId(3L);
        member.setDelivery(new TontineDelivery());

        CustomValidationException error = assertThrows(CustomValidationException.class,
                () -> service.updateChoices(member, 5L, List.of(choice(1L, RIZ_LOCAL))));

        assertTrue(error.getMessage().contains("commande"));
        verify(choiceRepository, never()).saveAll(any());
    }

    @Test
    void modification_neTouchePasLesPostesNonCites() {
        TontineMember member = new TontineMember();
        member.setId(3L);
        when(memberPackRepository.findByTontineMemberIdAndEndedAtIsNullOrderById(3L)).thenReturn(List.of(link()));
        when(packRepository.findById(5L)).thenReturn(Optional.of(pack()));
        TontineMemberPackChoice oil = new TontineMemberPackChoice();
        oil.setTontinePackItemId(2L);
        oil.setChosenArticleId(ANGA);
        oil.setChosenArticleName("Anga");
        oil.setCustomized(true);
        when(choiceRepository.findByTontineMemberPackId(7L)).thenReturn(List.of(oil));

        service.updateChoices(member, 5L, List.of(choice(1L, RIZ_LOCAL)));

        assertEquals(List.of(RIZ_LOCAL), chosenArticles());
    }

    private List<Long> chosenArticles() {
        return written.stream().map(TontineMemberPackChoice::getChosenArticleId).toList();
    }

    private static TontinePackDtos.PackChoiceRequest choice(long itemId, long articleId) {
        return new TontinePackDtos.PackChoiceRequest(5L, itemId, articleId);
    }

    private static TontineMemberPack link() {
        TontineMemberPack link = new TontineMemberPack();
        link.setId(7L);
        link.setTontineMemberId(3L);
        link.setPackId(5L);
        return link;
    }

    private static TontinePack pack() {
        TontinePack pack = new TontinePack();
        pack.setId(5L);
        pack.setName("Pack Premium");
        pack.getItems().add(item(1L, "Riz", RIZIZIA, "Rizizia", RIZ_LOCAL, "Riz local"));
        pack.getItems().add(item(2L, "Bouillon", MAGGI, "Magie", ANGA, "Anga"));
        return pack;
    }

    private static TontinePackItem item(long id, String label, long defaultId, String defaultName,
                                        long otherId, String otherName) {
        TontinePackItem item = new TontinePackItem();
        item.setId(id);
        item.setSlotLabel(label);
        item.setArticleId(defaultId);
        item.setArticleName(defaultName);
        item.getVariants().add(variant(item, defaultId, defaultName, 0));
        item.getVariants().add(variant(item, otherId, otherName, 1));
        return item;
    }

    private static TontinePackItemVariant variant(TontinePackItem item, long articleId, String name, int order) {
        TontinePackItemVariant variant = new TontinePackItemVariant();
        variant.setItem(item);
        variant.setArticleId(articleId);
        variant.setArticleName(name);
        variant.setSortOrder(order);
        return variant;
    }
}
