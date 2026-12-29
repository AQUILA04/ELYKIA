import { PayrollActiveScaleRuleCopy } from '../repositories/payroll-mirror.repository';

/** Arrondi HALF_UP à 2 décimales, comme CommissionScaleService.calculateAmount. */
export function halfUp2(value: number): number {
  if (!Number.isFinite(value)) {
    return 0;
  }
  const sign = value < 0 ? -1 : 1;
  const scaled = Math.abs(value) * 100;
  const truncated = Math.floor(scaled + 1e-9);
  const remainder = scaled - truncated;
  const rounded = remainder >= 0.5 - 1e-9 ? truncated + 1 : truncated;
  return (sign * rounded) / 100;
}

/**
 * Même formule que le serveur : seuil, pourcentage arrondi au franc inférieur (RG-31) ou forfait × opérations,
 * plafond, override de contrat s'il est présent. TIERED suit le pourcentage, comme le serveur.
 */
export function estimateCommissionLikeServer(
  rules: PayrollActiveScaleRuleCopy[],
  volumesByActivity: Record<string, number>,
  opCountsByActivity: Record<string, number> = {},
): number {
  let total = 0;
  for (const rule of rules) {
    const volume = volumesByActivity[rule.activityType] ?? 0;
    if (volume < (rule.minThreshold ?? 0)) {
      continue;
    }
    let earned = 0;
    if (rule.calcMode === 'FLAT_PER_OP') {
      const unit = rule.overrideFlat != null ? rule.overrideFlat : rule.flatAmount;
      const count = Math.max(opCountsByActivity[rule.activityType] ?? 0, 0);
      earned = unit * count;
    } else {
      const rate = rule.overrideRate != null ? rule.overrideRate : rule.ratePercent;
      // La marge évite qu'un 2 999,9999999 binaire soit ramené à 2 999.
      earned = Math.floor((volume * rate) / 100 + 1e-6);
    }
    if (rule.maxCap != null && earned > rule.maxCap) {
      earned = rule.maxCap;
    }
    total += halfUp2(earned);
  }
  return halfUp2(total);
}

export interface DayVolumes {
  volumes: Record<string, number>;
  counts: Record<string, number>;
}

/**
 * Volumes du jour à estimer. Le serveur connaît aussi les opérations saisies ailleurs ; le
 * téléphone connaît celles qui sont parties depuis la dernière lecture. Par activité, on
 * retient le plus complet des deux : « serveur + non envoyé » ou « tout le téléphone ».
 */
export function combineDayVolumes(server: DayVolumes, unsynced: DayVolumes, local: DayVolumes): DayVolumes {
  const activities = new Set([
    ...Object.keys(server.volumes), ...Object.keys(unsynced.volumes), ...Object.keys(local.volumes),
  ]);
  const result: DayVolumes = { volumes: {}, counts: {} };
  for (const activity of activities) {
    result.volumes[activity] = Math.max(
      (server.volumes[activity] ?? 0) + (unsynced.volumes[activity] ?? 0), local.volumes[activity] ?? 0);
    result.counts[activity] = Math.max(
      (server.counts[activity] ?? 0) + (unsynced.counts[activity] ?? 0), local.counts[activity] ?? 0);
  }
  return result;
}
