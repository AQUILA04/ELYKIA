package com.optimize.elykia.tontine.domain;

import com.optimize.common.entities.util.TontineParameterConstant;
import com.optimize.common.securities.service.ParameterService;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class TontineAllocationPolicyResolverTest {

    @Test
    void societyShareIsAlwaysV3EvenIfParameterStillSaysV2() {
        ParameterService parameters = mock(ParameterService.class);
        when(parameters.getValue(TontineParameterConstant.SOCIETY_SHARE_VERSION)).thenReturn("V2");
        V1TontineAllocationPolicy v1 = mock(V1TontineAllocationPolicy.class);
        V2TontineAllocationPolicy v2 = mock(V2TontineAllocationPolicy.class);
        V3TontineAllocationPolicy v3 = mock(V3TontineAllocationPolicy.class);
        TontineAllocationPolicyResolver resolver = new TontineAllocationPolicyResolver(parameters, v1, v2, v3);

        assertSame(v3, resolver.resolve());
        assertEquals("V3", resolver.currentVersion());
    }
}
