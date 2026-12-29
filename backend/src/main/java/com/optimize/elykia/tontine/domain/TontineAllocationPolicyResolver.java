package com.optimize.elykia.tontine.domain;

import com.optimize.common.entities.util.TontineParameterConstant;
import com.optimize.common.securities.service.ParameterService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class TontineAllocationPolicyResolver {

    private final ParameterService parameterService;
    private final V1TontineAllocationPolicy v1Policy;
    private final V2TontineAllocationPolicy v2Policy;
    private final V3TontineAllocationPolicy v3Policy;

    public TontineAllocationPolicy resolve() {
        return v3Policy;
    }

    /** La part société est calculée uniquement par la politique V3. */
    public String currentVersion() {
        return TontineParameterConstant.SOCIETY_SHARE_VERSION_V3;
    }

    public boolean isV2() {
        return v2Policy == resolve();
    }

    public boolean isV3() {
        return v3Policy == resolve();
    }
}
