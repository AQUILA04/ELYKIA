package com.optimize.elykia.ai.application;

import com.optimize.elykia.ai.domain.AiUserContext;
import com.optimize.elykia.ai.domain.SqlValidationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SqlValidatorTest {

    @Mock
    private SchemaCatalogService schemaCatalogService;

    private SqlValidator validator;

    @BeforeEach
    void setUp() {
        validator = new SqlValidator(schemaCatalogService);
    }

    @Test
    void acceptsValidSelect() {
        when(schemaCatalogService.isTableAllowed("credit")).thenReturn(true);
        assertDoesNotThrow(() -> validator.validate(
                "SELECT id, total_amount FROM credit WHERE date_reg = CURRENT_DATE LIMIT 10"));
    }

    @Test
    void acceptsColumnsContainingCreateOrUpdate() {
        when(schemaCatalogService.isTableAllowed("commercial_stock_request")).thenReturn(true);
        assertDoesNotThrow(() -> validator.validate(
                "SELECT id, created_at, updated_at, is_deleted FROM commercial_stock_request LIMIT 10"));
    }

    @Test
    void acceptsCteWithAllowedTable() {
        org.mockito.Mockito.lenient().when(schemaCatalogService.isTableAllowed("credit")).thenReturn(true);
        assertDoesNotThrow(() -> validator.validate(
                "WITH recent AS (SELECT id, total_amount FROM credit) SELECT COUNT(*) FROM recent"));
    }

    @Test
    void rejectsDelete() {
        SqlValidationException ex = assertThrows(SqlValidationException.class,
                () -> validator.validate("DELETE FROM credit WHERE id = 1"));
        assertTrue(ex.getMessage().contains("SELECT"));
    }

    @Test
    void rejectsForbiddenPgFunction() {
        assertThrows(SqlValidationException.class,
                () -> validator.validate("SELECT pg_sleep(5) FROM credit"));
    }

    @Test
    void rejectsDisallowedTable() {
        when(schemaCatalogService.isTableAllowed("users")).thenReturn(false);
        SqlValidationException ex = assertThrows(SqlValidationException.class,
                () -> validator.validate("SELECT * FROM users"));
        assertTrue(ex.getMessage().contains("non autorisée"));
    }

    @Test
    void rejectsStaffTableWithoutHrPermission() {
        AiUserContext promoter = AiUserContext.builder()
                .username("jdoe")
                .profil("PROMOTER")
                .roles(Set.of("ROLE_AI_CHAT"))
                .build();
        when(schemaCatalogService.isTableAllowed("staff_contract", promoter)).thenReturn(false);
        assertThrows(SqlValidationException.class,
                () -> validator.validate("SELECT * FROM staff_contract", promoter));
    }

    @Test
    void rejectsMultiStatement() {
        assertThrows(SqlValidationException.class,
                () -> validator.validate("SELECT 1; DROP TABLE credit"));
    }

    @Test
    void rejectsFunctionsOutsideTheAllowList() {
        for (String sql : new String[]{
                "SELECT query_to_xml_and_xmlschema('select 1', true, true, '')",
                "SELECT database_to_xml(true, true, '')",
                "SELECT \"pg_read_file\"('/etc/passwd')",
                "SELECT \"query_to_xml\"('select 1', true, true, '')",
                "SELECT pg_catalog.lower('x')",
                "SELECT set_config('role', 'none', true)",
                "SELECT repeat('a', 100000000)",
                "SELECT (SELECT dblink('x', 'y'))"}) {
            assertThrows(SqlValidationException.class, () -> validator.validate(sql), sql);
        }
    }

    @Test
    void rejectsCommentsQualifiedNamesAndEscapedLiterals() {
        for (String sql : new String[]{
                "SELECT lower/**/('x')",
                "SELECT 1 -- x",
                "SELECT * FROM public.credit",
                "SELECT * FROM \"public\" . credit",
                "SELECT E'a'",
                "SELECT U&\"d\\0061ta\" FROM credit",
                "SELECT $$x$$",
                "SELECT * FROM credit FOR UPDATE"}) {
            assertThrows(SqlValidationException.class, () -> validator.validate(sql), sql);
        }
    }

    @Test
    void rejectsCteNamedAfterATable() {
        when(schemaCatalogService.isTableAllowed("users")).thenReturn(false);
        assertThrows(SqlValidationException.class,
                () -> validator.validate("WITH users AS (SELECT * FROM users) SELECT * FROM users"));
    }
}
