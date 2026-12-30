package com.optimize.elykia.tontine.domain;

import com.optimize.common.entities.exception.CustomValidationException;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Répartit une cotisation entre les packs d'un membre (RG-22 à RG-25). Un versement couvre un nombre
 * entier de jours, soit de tous les packs, soit des seuls packs désignés.
 */
public final class TontinePackCollectionSplit {

    private TontinePackCollectionSplit() {
    }

    /**
     * @param packs          packs actifs du membre
     * @param coveredPackIds offres que le versement couvre ; vide : tous les packs
     * @return montant par liaison membre-pack
     */
    public static Map<Long, BigDecimal> split(BigDecimal amount, List<TontineMemberPack> packs,
                                              Set<Long> coveredPackIds) {
        List<TontineMemberPack> covered = packs;
        if (coveredPackIds != null && !coveredPackIds.isEmpty()) {
            covered = new ArrayList<>();
            for (TontineMemberPack pack : packs) {
                if (coveredPackIds.contains(pack.getPackId())) {
                    covered.add(pack);
                }
            }
            if (covered.size() != coveredPackIds.size()) {
                throw new CustomValidationException("Un pack désigné n'est pas suivi par ce membre.");
            }
        }
        BigDecimal stake = covered.stream().map(TontineMemberPack::getDailyStake)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        if (stake.signum() <= 0 || amount.remainder(stake).signum() != 0) {
            throw new CustomValidationException("Le versement doit être un multiple de "
                    + stake.stripTrailingZeros().toPlainString()
                    + " FCFA. Sinon, choisissez les packs que ce versement couvre.");
        }
        BigDecimal days = amount.divideToIntegralValue(stake);
        Map<Long, BigDecimal> result = new LinkedHashMap<>();
        for (TontineMemberPack pack : covered) {
            result.put(pack.getId(), pack.getDailyStake().multiply(days));
        }
        return result;
    }
}
