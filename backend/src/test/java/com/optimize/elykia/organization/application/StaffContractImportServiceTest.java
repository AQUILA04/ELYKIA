package com.optimize.elykia.organization.application;

import com.optimize.common.entities.enums.State;
import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.elykia.organization.domain.StaffContract;
import com.optimize.elykia.organization.domain.StaffMember;
import com.optimize.elykia.organization.infrastructure.persistence.StaffMemberRepository;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;

import java.io.ByteArrayOutputStream;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class StaffContractImportServiceTest {

    @Mock private StaffMemberRepository staffMemberRepository;
    @Mock private StaffContractLifecycleService contractLifecycleService;
    @Mock private StaffDirectoryService staffDirectoryService;

    private StaffContractImportService service;

    @BeforeEach
    void setUp() {
        service = new StaffContractImportService(staffMemberRepository, contractLifecycleService, staffDirectoryService);
    }

    @Test
    void unknownMatriculeDoesNotInventAContract() throws Exception {
        when(staffMemberRepository.findByMatriculeIgnoreCase("EMP-99999")).thenReturn(Optional.empty());

        var result = service.importWorkbook(workbook(
                new String[] {"matricule", "type", "debut"},
                new String[] {"EMP-99999", "CDI", "2026-01-01"}));

        assertEquals(0, result.created().size());
        assertEquals(1, result.errors().size());
        verify(contractLifecycleService, never()).createDraft(any(), any());
    }

    @Test
    void knownMatriculeCreatesADraftFromTheFileOnly() throws Exception {
        StaffMember member = new StaffMember();
        member.setId(12L);
        member.setMatricule("EMP-00012");
        member.setAgencyId(1L);
        member.setState(State.ENABLED);
        when(staffMemberRepository.findByMatriculeIgnoreCase("EMP-00012")).thenReturn(Optional.of(member));
        StaffContract draft = new StaffContract();
        draft.setId(44L);
        draft.setContractNumber("CTR-EMP-00012");
        when(contractLifecycleService.createDraft(eq(12L), any())).thenReturn(draft);

        var result = service.importWorkbook(workbook(
                new String[] {"matricule", "type", "debut", "fin", "salaire"},
                new String[] {"EMP-00012", "CDD", "2026-01-01", "2026-12-31", "150000"}));

        assertEquals(1, result.created().size());
        assertEquals("EMP-00012", result.created().get(0).matricule());
        verify(staffDirectoryService).assertAgencyAccess(1L);
    }

    @Test
    void emptyFileIsRejected() {
        MockMultipartFile file = new MockMultipartFile("file", "contrats.xlsx",
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", new byte[0]);
        assertThrows(CustomValidationException.class, () -> service.importWorkbook(file));
    }

    private static MockMultipartFile workbook(String[] header, String[] row) throws Exception {
        try (XSSFWorkbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            var sheet = wb.createSheet("contrats");
            var headerRow = sheet.createRow(0);
            for (int i = 0; i < header.length; i++) {
                headerRow.createCell(i).setCellValue(header[i]);
            }
            var data = sheet.createRow(1);
            for (int i = 0; i < row.length; i++) {
                data.createCell(i).setCellValue(row[i]);
            }
            wb.write(out);
            return new MockMultipartFile("file", "contrats.xlsx",
                    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", out.toByteArray());
        }
    }
}
