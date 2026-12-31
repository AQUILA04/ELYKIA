/** Packs suivis par un membre et règles de versement, identiques au serveur. */
export interface MemberPack {
  packUid: string;
  packServerId?: number | null;
  name: string;
  dailyStake: number;
  /** Article retenu par poste. Absent d'un pack choisi sur le téléphone tant que rien n'est personnalisé. */
  choices?: PackChoice[];
}

export interface PackVariant {
  articleUid: string;
  articleServerId: number;
  articleName: string;
  sortOrder: number;
}

export interface PackChoice {
  packItemUid: string;
  packItemServerId: number;
  slotLabel: string;
  articleUid: string;
  articleServerId: number;
  articleName: string;
  customized: boolean;
}

/** Poste d'un pack tel que stocké sur le téléphone. */
export interface PackSlotSource {
  id: string | number;
  serverId?: number | null;
  articleName: string;
  slotLabel?: string | null;
  defaultArticleId?: string | null;
  variantsJson?: string | null;
}

export interface PackSlot {
  packItemUid: string;
  packItemServerId: number;
  slotLabel: string;
  articleUid: string;
  defaultArticleUid: string | null;
  variants: PackVariant[];
}

function parseVariants(json: string | null | undefined): PackVariant[] {
  if (!json) return [];
  try {
    const variants = JSON.parse(json);
    return Array.isArray(variants) ? variants : [];
  } catch {
    return [];
  }
}

/** Postes à plusieurs articles, avec l'article retenu (le défaut tant que rien n'est choisi). */
export function packSlots(items: PackSlotSource[], choices: PackChoice[] | undefined): PackSlot[] {
  return items.flatMap(item => {
    const variants = parseVariants(item.variantsJson);
    if (variants.length < 2 || item.serverId == null) return [];
    const chosen = choices?.find(choice => choice.packItemUid === String(item.id));
    return [{
      packItemUid: String(item.id),
      packItemServerId: Number(item.serverId),
      slotLabel: item.slotLabel || item.articleName,
      articleUid: chosen?.articleUid ?? item.defaultArticleId ?? variants[0].articleUid,
      defaultArticleUid: item.defaultArticleId ?? null,
      variants
    }];
  });
}

/** Choix confirmés à l'écran : ils remplacent ceux des mêmes postes et comptent comme personnalisés. */
export function withSlotChoices(
  pack: MemberPack,
  slots: PackSlot[],
  selected: Record<string, string>
): MemberPack {
  const confirmed: PackChoice[] = slots.flatMap(slot => {
    const variant = slot.variants.find(v => v.articleUid === selected[slot.packItemUid]);
    return variant ? [{
      packItemUid: slot.packItemUid,
      packItemServerId: slot.packItemServerId,
      slotLabel: slot.slotLabel,
      articleUid: variant.articleUid,
      articleServerId: variant.articleServerId,
      articleName: variant.articleName,
      customized: true
    }] : [];
  });
  const others = (pack.choices ?? []).filter(c => !confirmed.some(n => n.packItemUid === c.packItemUid));
  return { ...pack, choices: [...others, ...confirmed] };
}

/** Format attendu par le serveur ; seuls les articles personnalisés partent, il retient les défauts. */
export function choicesForPush(packs: MemberPack[]) {
  return packs.flatMap(pack => (pack.choices ?? [])
    .filter(choice => choice.customized)
    .map(choice => ({
      tontinePackUid: pack.packUid,
      packItemId: choice.packItemServerId,
      articleId: choice.articleServerId
    })));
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
