package com.optimize.elykia.tontine.domain;

import com.optimize.common.entities.util.TontineParameterConstant;
import com.optimize.common.securities.service.ParameterService;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class TontineAllocationPolicyResolverTest {

    @ParameterizedTest
    @CsvSource(nullValues = "null", value = {
            "2026, V2,   V2",
            "2026, V1,   V1",
            "2026, null, V3",
            "2026, V3,   V3",
            "2027, V2,   V3",
            "2027, V1,   V3"
    })
    void v3IsNotRetroactive(int sessionYear, String parameter, String expected) {
        ParameterService parameters = mock(ParameterService.class);
        when(parameters.getValue(TontineParameterConstant.SOCIETY_SHARE_VERSION)).thenReturn(parameter);
        V1TontineAllocationPolicy v1 = mock(V1TontineAllocationPolicy.class);
        V2TontineAllocationPolicy v2 = mock(V2TontineAllocationPolicy.class);
        V3TontineAllocationPolicy v3 = mock(V3TontineAllocationPolicy.class);
        TontineAllocationPolicyResolver resolver = new TontineAllocationPolicyResolver(parameters, v1, v2, v3);
        TontineSession session = new TontineSession();
        session.setYear(sessionYear);
        TontineMember member = new TontineMember();
        member.setTontineSession(session);

        assertSame(Map.of("V1", v1, "V2", v2, "V3", v3).get(expected), resolver.resolve(member));
    }
}
