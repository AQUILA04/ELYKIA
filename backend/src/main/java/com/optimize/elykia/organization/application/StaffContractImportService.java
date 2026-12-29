package com.optimize.elykia.organization.application;

import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.elykia.organization.domain.StaffContract;
import com.optimize.elykia.organization.domain.StaffMember;
import com.optimize.elykia.organization.domain.StaffRemunerationMode;
import com.optimize.elykia.organization.infrastructure.persistence.StaffMemberRepository;
import lombok.RequiredArgsConstructor;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.io.InputStream;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Import initial des contrats (Q-06) : le fichier est la seule source.
 * Aucun contrat n'est inventé pour une ligne absente ou un matricule inconnu.
 */
@Service
@RequiredArgsConstructor
public class StaffContractImportService {

    private final StaffMemberRepository staffMemberRepository;
    private final StaffContractLifecycleService contractLifecycleService;
    private final StaffDirectoryService staffDirectoryService;

    @Transactional
    public ImportResult importWorkbook(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new CustomValidationException("Choisissez un fichier Excel de contrats.");
        }
        String name = file.getOriginalFilename() != null ? file.getOriginalFilename().toLowerCase(Locale.ROOT) : "";
        if (!name.endsWith(".xlsx") && !name.endsWith(".xls")) {
            throw new CustomValidationException("Le fichier doit être un classeur Excel (.xlsx ou .xls).");
        }

        DataFormatter formatter = new DataFormatter();
        List<ImportedContract> created = new ArrayList<>();
        List<ImportError> errors = new ArrayList<>();

        try (InputStream in = file.getInputStream(); Workbook workbook = WorkbookFactory.create(in)) {
            Sheet sheet = workbook.getNumberOfSheets() > 0 ? workbook.getSheetAt(0) : null;
            if (sheet == null) {
                throw new CustomValidationException("Le classeur ne contient aucune feuille.");
            }
            Row header = sheet.getRow(0);
            if (header == null) {
                throw new CustomValidationException("La première ligne doit nommer les colonnes.");
            }
            int matriculeCol = column(header, formatter, "matricule");
            int typeCol = column(header, formatter, "type");
            int startCol = column(header, formatter, "debut");
            int endCol = optionalColumn(header, formatter, "fin");
            int salaryCol = optionalColumn(header, formatter, "salaire");
            int roleCol = optionalColumn(header, formatter, "poste");
            int modeCol = optionalColumn(header, formatter, "mode");
            if (matriculeCol < 0 || typeCol < 0 || startCol < 0) {
                throw new CustomValidationException(
                        "Colonnes obligatoires : matricule, type, debut. Colonnes facultatives : fin, salaire, poste, mode.");
            }

            for (int i = 1; i <= sheet.getLastRowNum(); i++) {
                Row row = sheet.getRow(i);
                if (row == null || isBlank(row, formatter)) {
                    continue;
                }
                int line = i + 1;
                try {
                    created.add(importRow(row, formatter, matriculeCol, typeCol, startCol, endCol, salaryCol, roleCol, modeCol));
                } catch (CustomValidationException ex) {
                    errors.add(new ImportError(line, ex.getMessage()));
                }
            }
        } catch (CustomValidationException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new CustomValidationException("Lecture du fichier Excel impossible : " + ex.getMessage());
        }

        if (created.isEmpty() && errors.isEmpty()) {
            throw new CustomValidationException("Le fichier ne contient aucune ligne de contrat.");
        }
        return new ImportResult(created, errors);
    }

    private ImportedContract importRow(
            Row row,
            DataFormatter formatter,
            int matriculeCol,
            int typeCol,
            int startCol,
            int endCol,
            int salaryCol,
            int roleCol,
            int modeCol) {
        String matricule = cell(row, formatter, matriculeCol);
        if (!StringUtils.hasText(matricule)) {
            throw new CustomValidationException("Matricule manquant.");
        }
        StaffMember member = staffMemberRepository.findByMatriculeIgnoreCase(matricule.trim())
                .orElseThrow(() -> new CustomValidationException(
                        "Aucun collaborateur ne porte le matricule " + matricule.trim() + "."));
        staffDirectoryService.assertAgencyAccess(member.getAgencyId());

        String type = cell(row, formatter, typeCol);
        LocalDate start = parseDate(cell(row, formatter, startCol), "debut");
        LocalDate end = endCol >= 0 ? parseOptionalDate(cell(row, formatter, endCol), "fin") : null;
        BigDecimal salary = salaryCol >= 0 ? parseSalary(cell(row, formatter, salaryCol)) : BigDecimal.ZERO;
        String role = roleCol >= 0 ? emptyToNull(cell(row, formatter, roleCol)) : null;
        StaffRemunerationMode mode = modeCol >= 0 ? parseMode(cell(row, formatter, modeCol)) : null;

        StaffContract draft = contractLifecycleService.createDraft(member.getId(),
                new StaffContractLifecycleService.ContractCreateCommand(
                        type, role, mode, salary, start, end, null, null, "Import Excel initial"));
        return new ImportedContract(draft.getId(), draft.getContractNumber(), member.getMatricule());
    }

    private static int column(Row header, DataFormatter formatter, String expected) {
        int found = optionalColumn(header, formatter, expected);
        return found;
    }

    private static int optionalColumn(Row header, DataFormatter formatter, String expected) {
        for (int i = 0; i < header.getLastCellNum(); i++) {
            String value = formatter.formatCellValue(header.getCell(i)).trim().toLowerCase(Locale.ROOT)
                    .replace("é", "e").replace("è", "e");
            if (expected.equals(value)) {
                return i;
            }
        }
        return -1;
    }

    private static boolean isBlank(Row row, DataFormatter formatter) {
        for (int i = 0; i < row.getLastCellNum(); i++) {
            if (StringUtils.hasText(formatter.formatCellValue(row.getCell(i)))) {
                return false;
            }
        }
        return true;
    }

    private static String cell(Row row, DataFormatter formatter, int index) {
        Cell cell = row.getCell(index);
        return cell == null ? "" : formatter.formatCellValue(cell).trim();
    }

    private static LocalDate parseDate(String raw, String field) {
        if (!StringUtils.hasText(raw)) {
            throw new CustomValidationException("Date " + field + " manquante.");
        }
        try {
            return LocalDate.parse(raw.trim());
        } catch (DateTimeParseException ex) {
            throw new CustomValidationException("Date " + field + " invalide (AAAA-MM-JJ) : " + raw);
        }
    }

    private static LocalDate parseOptionalDate(String raw, String field) {
        return StringUtils.hasText(raw) ? parseDate(raw, field) : null;
    }

    private static BigDecimal parseSalary(String raw) {
        if (!StringUtils.hasText(raw)) {
            return BigDecimal.ZERO;
        }
        try {
            BigDecimal value = new BigDecimal(raw.trim().replace(" ", "").replace(",", "."));
            if (value.signum() < 0) {
                throw new CustomValidationException("Le salaire de base ne peut pas être négatif.");
            }
            return value;
        } catch (NumberFormatException ex) {
            throw new CustomValidationException("Salaire invalide : " + raw);
        }
    }

    private static StaffRemunerationMode parseMode(String raw) {
        if (!StringUtils.hasText(raw)) {
            return null;
        }
        try {
            return StaffRemunerationMode.valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new CustomValidationException("Mode de rémunération inconnu : " + raw);
        }
    }

    private static String emptyToNull(String value) {
        return StringUtils.hasText(value) ? value : null;
    }

    public record ImportResult(List<ImportedContract> created, List<ImportError> errors) {}
    public record ImportedContract(Long id, String contractNumber, String matricule) {}
    public record ImportError(int line, String message) {}
}
