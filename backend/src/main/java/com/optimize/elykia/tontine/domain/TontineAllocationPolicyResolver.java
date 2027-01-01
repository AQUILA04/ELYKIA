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

    /** Première année de session calculée en V3 : la règle n'est pas rétroactive. */
    public static final int FIRST_V3_SESSION_YEAR = 2027;

    public TontineAllocationPolicy resolve(TontineMember member) {
        return switch (versionOf(member)) {
            case TontineParameterConstant.SOCIETY_SHARE_VERSION_V1 -> v1Policy;
            case TontineParameterConstant.SOCIETY_SHARE_VERSION_V2 -> v2Policy;
            default -> v3Policy;
        };
    }

    /**
     * Les sessions antérieures à 2027 gardent la règle sous laquelle elles ont été saisies (paramètre
     * {@code TONTINE_SOCIETY_SHARE_VERSION}) ; sans paramètre V1 ou V2, et dès 2027, c'est V3.
     */
    public String versionOf(TontineMember member) {
        TontineSession session = member != null ? member.getTontineSession() : null;
        if (session == null || session.getYear() == null || session.getYear() >= FIRST_V3_SESSION_YEAR) {
            return TontineParameterConstant.SOCIETY_SHARE_VERSION_V3;
        }
        return currentVersion();
    }

    /** Règle configurée pour les sessions antérieures à 2027 : V1 ou V2 si demandée, V3 sinon. */
    public String currentVersion() {
        String configured = parameterService.getValue(TontineParameterConstant.SOCIETY_SHARE_VERSION);
        String version = configured == null ? "" : configured.trim().toUpperCase();
        return TontineParameterConstant.SOCIETY_SHARE_VERSION_V1.equals(version)
                || TontineParameterConstant.SOCIETY_SHARE_VERSION_V2.equals(version)
                ? version
                : TontineParameterConstant.SOCIETY_SHARE_VERSION_V3;
    }
}
