package com.optimize.elykia.inventory.application;

import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.common.securities.security.agency.AgencyContext;
import com.optimize.elykia.inventory.domain.StockCount;
import com.optimize.elykia.inventory.infrastructure.persistence.StockCountRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class StockCountServiceAgencyTest {

    @Mock private StockCountRepository countRepository;
    @Mock private WarehouseStockService warehouseStockService;
    @Mock private StockAdjustmentService stockAdjustmentService;
    @InjectMocks private StockCountService service;

    @BeforeEach
    void countOfAgencyTwoSeenFromAgencyOne() {
        StockCount count = new StockCount();
        count.setAgencyId(2L);
        when(countRepository.findById(5L)).thenReturn(Optional.of(count));
        when(countRepository.findByIdForUpdate(5L)).thenReturn(Optional.of(count));
        AgencyContext.setCurrentAgencyId(1L);
    }

    @AfterEach
    void clear() {
        AgencyContext.clear();
    }

    @Test
    void refusesToRecordOrPostACountFromAnotherWorkingAgency() {
        assertThatThrownBy(() -> service.recordCount(5L, 9L, 1, 24, null, "magasinier"))
                .isInstanceOf(CustomValidationException.class)
                .hasMessageContaining("autre agence");
        assertThatThrownBy(() -> service.approveAndPost(5L, "gestionnaire"))
                .isInstanceOf(CustomValidationException.class)
                .hasMessageContaining("autre agence");
        verifyNoInteractions(warehouseStockService, stockAdjustmentService);
    }
}
