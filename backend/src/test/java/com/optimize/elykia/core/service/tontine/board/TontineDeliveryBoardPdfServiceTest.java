package com.optimize.elykia.core.service.tontine.board;

import com.itextpdf.kernel.pdf.PdfDocument;
import com.itextpdf.kernel.pdf.PdfReader;
import com.itextpdf.kernel.pdf.canvas.parser.PdfTextExtractor;
import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.elykia.core.dto.tontine.board.TontineDeliveryBoardSummaryDto;
import com.optimize.elykia.core.enumaration.StockRequestStatus;
import com.optimize.elykia.core.enumaration.TontineMemberDeliveryStatus;
import com.optimize.elykia.core.service.report.PdfHtmlRenderer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.thymeleaf.TemplateEngine;
import org.thymeleaf.spring6.SpringTemplateEngine;
import org.thymeleaf.templatemode.TemplateMode;
import org.thymeleaf.templateresolver.ClassLoaderTemplateResolver;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TontineDeliveryBoardPdfServiceTest {

    private static final LocalDate TODAY = LocalDate.now();

    @Mock
    private TontineDeliveryBoardService boardService;

    private TontineDeliveryBoardPdfService service;
    private List<TontineDeliveryBoardCalculator.Classified> members;

    @BeforeEach
    void setUp() {
        service = new TontineDeliveryBoardPdfService(boardService, realTemplateEngine(), new PdfHtmlRenderer());
        members = TontineDeliveryBoardCalculator.classify(rows(), links());
    }

    @Test
    void everyCategoryProducesAPdf() throws Exception {
        stubBoard();
        for (TontineDeliveryBoardPdfSection section : TontineDeliveryBoardPdfSection.values()) {
            byte[] pdf = service.generate(section, 2026, null, null, null);
            assertThat(pdf).as(section.name()).startsWith("%PDF".getBytes());
            String text = text(pdf);
            assertThat(text).as(section.name()).contains(section.title());
            keep(section.fileSlug(), pdf);
        }
    }

    @Test
    void summaryListsTheKeyFigures() throws Exception {
        stubBoard();
        String text = text(service.generate(TontineDeliveryBoardPdfSection.SUMMARY, 2026, "COM1", "Bè", null));

        assertThat(text).contains("Montant livré sur le total de la session");
        assertThat(text).contains("Part société acquise");
        assertThat(text).contains("Livraisons directes");
        assertThat(text).contains("COM1");
    }

    @Test
    void memberListShowsTheDetailOfEachStage() throws Exception {
        stubBoard();
        String text = text(service.generate(TontineDeliveryBoardPdfSection.WITH_COMMERCIAL, 2026, null, null, null));

        assertThat(text).contains("Chez le commercial").contains("DST-901").contains("sorti il y a 9 j");
        assertThat(text).contains("NOM4");
    }

    @Test
    void fileNameCarriesYearAndCategory() {
        assertThat(service.fileName(TontineDeliveryBoardPdfSection.DIRECT, 2026))
                .isEqualTo("livraisons-tontine-2026-livraisons-directes.pdf");
    }

    @Test
    void unknownCategoryIsRejected() {
        assertThatThrownBy(() -> TontineDeliveryBoardPdfSection.parse("nope"))
                .isInstanceOf(CustomValidationException.class);
        assertThat(TontineDeliveryBoardPdfSection.parse(" with_commercial ")).isEqualTo(TontineDeliveryBoardPdfSection.WITH_COMMERCIAL);
    }

    // ---------------------------------------------------------------- aides

    private void stubBoard() {
        TontineDeliveryBoardSummaryDto summary = TontineDeliveryBoardCalculator.summarize(2026, "CLOSED", null,
                List.of("Bè"), members, List.of(new BoardItemRow(13L, "Riz 25 kg", 5), new BoardItemRow(14L, "Huile 5 L", 2)),
                TODAY, Integer.MAX_VALUE, Integer.MAX_VALUE);
        when(boardService.fullSummary(any(), any(), any())).thenReturn(summary);
        lenient().when(boardService.exportMembers(eq(2026), any(), any(), any(), any(), any(), any())).thenAnswer(invocation -> {
            String stage = invocation.getArgument(1);
            return members.stream()
                    .filter(TontineDeliveryBoardCalculator.stageFilter(stage))
                    .sorted(TontineDeliveryBoardCalculator.memberOrder(TODAY))
                    .map(m -> TontineDeliveryBoardCalculator.toDto(m, TODAY))
                    .toList();
        });
    }

    private static List<BoardMemberRow> rows() {
        List<BoardMemberRow> rows = new ArrayList<>();
        rows.add(row(1L, null, null, TontineMemberDeliveryStatus.PENDING, null));
        rows.add(row(2L, 12L, 200.0, TontineMemberDeliveryStatus.PENDING, TODAY.plusDays(2)));
        rows.add(row(3L, 12L, 300.0, TontineMemberDeliveryStatus.VALIDATED, null));
        rows.add(row(4L, 13L, 400.0, TontineMemberDeliveryStatus.VALIDATED, null));
        rows.add(row(5L, 14L, 500.0, TontineMemberDeliveryStatus.DELIVERED, null));
        rows.add(row(6L, 15L, 600.0, TontineMemberDeliveryStatus.DELIVERED, null));
        return rows;
    }

    private static List<BoardLinkRow> links() {
        return List.of(
                new BoardLinkRow(13L, 901L, "DST-901", StockRequestStatus.DELIVERED, "COM1", TODAY.minusDays(12), TODAY.minusDays(9)),
                new BoardLinkRow(14L, 901L, "DST-901", StockRequestStatus.DELIVERED, "COM1", TODAY.minusDays(12), TODAY.minusDays(9)),
                new BoardLinkRow(12L, 902L, "DST-902", StockRequestStatus.CREATED, "COM1", TODAY, null));
    }

    private static BoardMemberRow row(long memberId, Long deliveryId, Double amount,
                                      TontineMemberDeliveryStatus status, LocalDate planned) {
        return new BoardMemberRow(memberId, memberId, "C" + memberId, "Prénom" + memberId, "NOM" + memberId,
                "9000000" + memberId, "Bè", "COM1", status, 1000.0, 100.0, deliveryId, amount, planned,
                status == TontineMemberDeliveryStatus.DELIVERED ? LocalDateTime.now() : null,
                deliveryId == null ? null : "TD-" + deliveryId);
    }

    private static TemplateEngine realTemplateEngine() {
        ClassLoaderTemplateResolver resolver = new ClassLoaderTemplateResolver();
        resolver.setPrefix("templates/");
        resolver.setSuffix(".html");
        resolver.setTemplateMode(TemplateMode.HTML);
        resolver.setCharacterEncoding("UTF-8");
        TemplateEngine engine = new SpringTemplateEngine();
        engine.setTemplateResolver(resolver);
        return engine;
    }

    private static String text(byte[] pdfBytes) throws IOException {
        StringBuilder text = new StringBuilder();
        try (PdfDocument pdf = new PdfDocument(new PdfReader(new ByteArrayInputStream(pdfBytes)))) {
            for (int i = 1; i <= pdf.getNumberOfPages(); i++) {
                text.append(PdfTextExtractor.getTextFromPage(pdf.getPage(i))).append('\n');
            }
        }
        return text.toString().replace(' ', ' ');
    }

    /** Garde le PDF dans target/ pour une relecture visuelle. */
    private static void keep(String name, byte[] pdf) throws IOException {
        Path dir = Path.of("target", "pdf-preview");
        Files.createDirectories(dir);
        Files.write(dir.resolve("livraisons-tontine-" + name + ".pdf"), pdf);
    }
}
