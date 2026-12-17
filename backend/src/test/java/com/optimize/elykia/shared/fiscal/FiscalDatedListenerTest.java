package com.optimize.elykia.shared.fiscal;

import com.optimize.elykia.shared.time.FixedClocks;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

import java.time.Clock;
import java.time.LocalDate;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class FiscalDatedListenerTest {

    private final ClosedYearCheck closedYears = mock(ClosedYearCheck.class);

    @Test
    void aBackdatedWriteIsCheckedAgainstItsYearAndAgency() {
        listener().onWrite(row(LocalDate.of(2027, 12, 30), false));

        verify(closedYears).ensureWritable(4L, LocalDate.of(2027, 12, 30));
    }

    @Test
    void theCurrentYearNeedsNoLookup() {
        listener().onWrite(row(LocalDate.of(2028, 1, 1), false));
        listener().onWrite(row(null, false));

        verify(closedYears, never()).ensureWritable(any(), any());
    }

    @Test
    void anUpdateIsCheckedOnlyWhenItCancelsTheRow() {
        listener().onUpdate(row(LocalDate.of(2027, 3, 1), false));
        verify(closedYears, never()).ensureWritable(any(), any());

        listener().onUpdate(row(LocalDate.of(2027, 3, 1), true));
        verify(closedYears).ensureWritable(4L, LocalDate.of(2027, 3, 1));
    }

    @SuppressWarnings("unchecked")
    private FiscalDatedListener listener() {
        ObjectProvider<ClosedYearCheck> checks = mock(ObjectProvider.class);
        ObjectProvider<Clock> clocks = mock(ObjectProvider.class);
        when(checks.getIfAvailable()).thenReturn(closedYears);
        when(clocks.getIfAvailable()).thenReturn(FixedClocks.at(LocalDate.of(2028, 2, 1)));
        return new FiscalDatedListener(checks, clocks);
    }

    private static FiscalDated row(LocalDate date, boolean cancelled) {
        return new FiscalDated() {
            @Override
            public LocalDate fiscalDate() {
                return date;
            }

            @Override
            public Long fiscalAgencyId() {
                return 4L;
            }

            @Override
            public boolean fiscalCancelled() {
                return cancelled;
            }
        };
    }
}
