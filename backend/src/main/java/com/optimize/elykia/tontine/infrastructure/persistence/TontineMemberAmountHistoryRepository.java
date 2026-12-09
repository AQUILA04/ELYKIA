package com.optimize.elykia.tontine.infrastructure.persistence;

import com.optimize.common.entities.repository.GenericRepository;
import com.optimize.elykia.tontine.web.dto.TontineMemberAmountHistoryRespDto;
import com.optimize.elykia.tontine.domain.TontineMemberAmountHistory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;

@Repository
public interface TontineMemberAmountHistoryRepository extends GenericRepository<TontineMemberAmountHistory, Long> {

    @Query("SELECT new com.optimize.elykia.tontine.web.dto.TontineMemberAmountHistoryRespDto(" +
           "h.id, " +
           "tm.id, " +
           "CAST(h.amount AS Double), " +
           "h.startDate, " +
           "h.creationDate) " +
           "FROM TontineMemberAmountHistory h " +
           "JOIN h.tontineMember tm " +
           "JOIN tm.tontineSession s " +
           "LEFT JOIN tm.client c " +
           "WHERE s.year = :year " +
           "AND (:commercial IS NULL OR c.tontineCollector = :commercial)")
    List<TontineMemberAmountHistoryRespDto> findHistoryDto(
            @Param("year") Integer year,
            @Param("commercial") String commercial);

    @Query("SELECT new com.optimize.elykia.tontine.web.dto.TontineMemberAmountHistoryRespDto(" +
           "h.id, " +
           "tm.id, " +
           "CAST(h.amount AS Double), " +
           "h.startDate, " +
           "h.creationDate) " +
           "FROM TontineMemberAmountHistory h " +
           "JOIN h.tontineMember tm " +
           "JOIN tm.tontineSession s " +
           "LEFT JOIN tm.client c " +
           "WHERE s.year = :year " +
           "AND (:commercial IS NULL OR c.tontineCollector = :commercial)")
    Page<TontineMemberAmountHistoryRespDto> findHistoryDtoPage(
            @Param("year") Integer year,
            @Param("commercial") String commercial,
            Pageable pageable);

    List<TontineMemberAmountHistory> findByTontineMember_IdOrderByStartDateAsc(Long tontineMemberId);

    @Query("SELECT h FROM TontineMemberAmountHistory h JOIN FETCH h.tontineMember m WHERE m.id IN :memberIds")
    List<TontineMemberAmountHistory> findByMemberIds(@Param("memberIds") Collection<Long> memberIds);
}
