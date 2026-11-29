package com.optimize.elykia.tontine.application;

import com.optimize.elykia.tontine.web.dto.TontineCollectionKpiDto;
import com.optimize.elykia.tontine.web.dto.TontineCollectionWebDto;
import com.optimize.elykia.tontine.infrastructure.persistence.TontineCollectionRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;

@Service
@RequiredArgsConstructor
@Slf4j
public class TontineCollectionWebService {

    private final TontineCollectionRepository tontineCollectionRepository;

    /** Ecarts des parts société réajustées, ajoutés au total de la période. */
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private com.optimize.elykia.tontine.infrastructure.persistence.TontineSocietyShareAdjustmentRepository adjustmentRepository;

    public Page<TontineCollectionWebDto> getCollectionsForWeb(LocalDateTime dateFrom, LocalDateTime dateTo, String commercial, Pageable pageable) {
        log.info("Fetching Tontine Collections between {} and {} for commercial: {}", dateFrom, dateTo, commercial != null ? commercial : "ALL");

        if (commercial != null && !commercial.trim().isEmpty() && !commercial.equals("all")) {
            return tontineCollectionRepository.findWebDtosByCommercialAndDateRange(commercial, dateFrom, dateTo, pageable);
        } else {
            return tontineCollectionRepository.findWebDtosByDateRange(dateFrom, dateTo, pageable);
        }
    }

    public TontineCollectionKpiDto getKpiSummary(LocalDateTime dateFrom, LocalDateTime dateTo, String commercial) {
        log.info("Fetching Tontine Collection KPIs between {} and {} for commercial: {}", dateFrom, dateTo, commercial != null ? commercial : "ALL");

        Double totalAmount;
        Long totalMises;

        Double totalSocietyShare;

        if (commercial != null && !commercial.trim().isEmpty() && !commercial.equals("all")) {
            totalAmount = tontineCollectionRepository.sumAmountByCommercialAndDateRange(commercial, dateFrom, dateTo);
            totalMises = tontineCollectionRepository.countCollectionsByCommercialAndDateRange(commercial, dateFrom, dateTo);
            totalSocietyShare = tontineCollectionRepository.sumSocietyShareByCommercialAndDateRange(commercial, dateFrom, dateTo);
            if (adjustmentRepository != null) {
                totalSocietyShare = nz(totalSocietyShare)
                        + nz(adjustmentRepository.sumDeltaByCommercialAndDateRange(commercial, dateFrom, dateTo));
            }
        } else {
            totalAmount = tontineCollectionRepository.sumAmountByDateRange(dateFrom, dateTo);
            totalMises = tontineCollectionRepository.countCollectionsByDateRange(dateFrom, dateTo);
            totalSocietyShare = tontineCollectionRepository.sumSocietyShareByDateRange(dateFrom, dateTo);
            if (adjustmentRepository != null) {
                totalSocietyShare = nz(totalSocietyShare) + nz(adjustmentRepository.sumDeltaByDateRange(dateFrom, dateTo));
            }
        }

        return TontineCollectionKpiDto.builder()
                .totalMises(totalMises != null ? totalMises : 0L)
                .totalMontant(totalAmount != null ? totalAmount : 0.0)
                .totalSocietyShare(totalSocietyShare != null ? totalSocietyShare : 0.0)
                .build();
    }

    private static double nz(Double value) {
        return value != null ? value : 0.0;
    }
}
