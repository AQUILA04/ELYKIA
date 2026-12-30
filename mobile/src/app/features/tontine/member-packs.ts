/** Packs suivis par un membre et règles de versement, identiques au serveur. */
export interface MemberPack {
  packUid: string;
  packServerId?: number | null;
  name: string;
  dailyStake: number;
}

export function parseMemberPacks(member: { packsJson?: string | null } | null | undefined): MemberPack[] {
  if (!member?.packsJson) return [];
  try {
    const packs = JSON.parse(member.packsJson);
    return Array.isArray(packs) ? packs : [];
  } catch {
    return [];
  }
}

export function totalDailyStake(packs: MemberPack[]): number {
  return packs.reduce((total, pack) => total + Number(pack.dailyStake), 0);
}

/**
 * À plusieurs packs, un versement couvre des jours entiers : de tous les packs, ou des seuls packs cochés.
 * Renvoie le message à afficher, ou null si le versement est accepté.
 */
export function packPaymentError(amount: number, packs: MemberPack[], coveredUids: string[]): string | null {
  if (packs.length < 2) return null;
  const covered = coveredUids.length > 0 ? packs.filter((pack) => coveredUids.includes(pack.packUid)) : packs;
  const stake = totalDailyStake(covered);
  if (stake > 0 && Number(amount) % stake === 0) return null;
  return `Le versement doit être un multiple de ${stake} FCFA. Sinon, choisissez les packs que ce versement couvre.`;
}

/** Offre ouverte à l'adhésion à la date donnée (AAAA-MM-JJ). */
export function isOfferOpen(
  offer: { enrollmentStartDate?: string | null; enrollmentEndDate?: string | null },
  today: string
): boolean {
  return (!offer.enrollmentStartDate || offer.enrollmentStartDate <= today)
    && (!offer.enrollmentEndDate || offer.enrollmentEndDate >= today);
}
