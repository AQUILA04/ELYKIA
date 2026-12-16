package com.optimize.elykia.core.service.tontine.gap;

import com.optimize.elykia.core.service.tontine.gap.TontineStockGapQuery.Agg;
import com.optimize.elykia.core.service.tontine.gap.TontineStockGapQuery.ArticleQty;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.ResultSetExtractor;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.List;
import java.util.stream.LongStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class TontineStockGapQueryTest {

    private NamedParameterJdbcTemplate jdbc;
    private TontineStockGapQuery query;

    @BeforeEach
    void setUp() throws SQLException {
        jdbc = mock(NamedParameterJdbcTemplate.class);
        query = new TontineStockGapQuery(jdbc);
        when(jdbc.query(anyString(), any(MapSqlParameterSource.class), any(RowMapper.class))).thenAnswer(invocation -> {
            String sql = invocation.getArgument(0);
            RowMapper<?> mapper = invocation.getArgument(2);
            return List.of(mapper.mapRow(resultSet(sql), 0));
        });
        when(jdbc.query(anyString(), any(MapSqlParameterSource.class), any(ResultSetExtractor.class)))
                .thenAnswer(invocation -> {
                    ResultSetExtractor<?> extractor = invocation.getArgument(2);
                    ResultSet rs = mock(ResultSet.class);
                    when(rs.next()).thenReturn(false);
                    return extractor.extractData(rs);
                });
    }

    @Test
    void readsEachAggregateAndSkipsAnEmptyWarehouseList() throws SQLException {
        LocalDate day = LocalDate.of(2026, 12, 14);
        List<Agg> need = query.need(day, false, "COM1", List.of("PENDING"), false, 10);
        List<Agg> unlinked = query.need(null, true, "", List.of("VALIDATED"), true, 10);
        List<Agg> promised = query.promisedBefore(day, false, "COM1", List.of("PENDING"));
        List<Agg> stock = query.stock(2026, "COM1");
        List<TontineStockGapQuery.StatusQty> coming = query.openByStatus("");
        assertEquals(10, need.get(0).quantity());
        assertEquals("YADAH", unlinked.get(0).articleName());
        assertEquals(0, promised.get(0).quantity());
        assertEquals(Integer.MAX_VALUE, stock.get(0).quantity());
        assertEquals(2, coming.get(0).quantity());

        assertTrue(query.warehouse(List.of()).isEmpty());
        List<Long> ids = LongStream.rangeClosed(1, 501).boxed().toList();
        List<ArticleQty> warehouse = query.warehouse(ids);
        assertEquals(2, warehouse.size());
        assertEquals(4, warehouse.get(0).quantity());

        assertEquals(1, query.contributions(day, false, "COM1", List.of("PENDING")).size());
        assertEquals(3, query.contributions(day, false, "COM1", List.of("PENDING")).get(0).quantity());
        assertEquals(2, query.toShip(day, true, List.of("PENDING")).size());
        query.lock(true, null);
        query.lock(false, day);
    }

    private static ResultSet resultSet(String sql) throws SQLException {
        ResultSet rs = mock(ResultSet.class);
        when(rs.getString(anyString())).thenReturn("COM1");
        when(rs.getLong(anyString())).thenReturn(1L);
        when(rs.getInt(anyString())).thenReturn(3);
        when(rs.getDouble(anyString())).thenReturn(1500d);
        if (sql.contains("GREATEST")) {
            when(rs.findColumn("article_name")).thenThrow(new SQLException("absente"));
            when(rs.getString("name")).thenReturn("YADAH");
            when(rs.getObject("qty")).thenReturn(4);
        } else if (sql.contains("available_quantity")) {
            when(rs.findColumn("article_name")).thenThrow(new SQLException("absente"));
            when(rs.getObject("qty")).thenReturn(Long.MAX_VALUE);
        } else if (sql.contains("planned_delivery_date <")) {
            when(rs.findColumn("article_name")).thenThrow(new SQLException("absente"));
            when(rs.getObject("qty")).thenReturn(-5);
        } else if (sql.contains("article_name")) {
            when(rs.findColumn("article_name")).thenReturn(1);
            when(rs.getString("article_name")).thenReturn("YADAH");
            when(rs.getObject("qty")).thenReturn(10);
        } else if (sql.contains("tontine_delivery_item i")) {
            when(rs.findColumn("article_name")).thenThrow(new SQLException("absente"));
            when(rs.getObject("qty")).thenReturn(null);
        } else {
            when(rs.findColumn("article_name")).thenThrow(new SQLException("absente"));
            when(rs.getObject("qty")).thenReturn(2);
        }
        return rs;
    }
}
