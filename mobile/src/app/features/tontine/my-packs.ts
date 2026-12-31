import { packSlots, PackSlotSource, parseMemberPacks } from './member-packs';

/** « Mes packs » : avancement de chaque membre en pack, calculé sur les données du téléphone. */
export interface MyPackSource {
  id: string;
  clientName?: string | null;
  packName?: string | null;
  packPrice?: number | null;
  dailyStake?: number | null;
  availableContribution?: number | null;
  registrationDate?: string | null;
  packsJson?: string | null;
}

export interface MyPackRow {
  memberId: string;
  clientName: string;
  packName: string;
  price: number;
  available: number;
  projected: number;
  shortfall: number;
  status: 'BEHIND' | 'ON_TRACK' | 'REACHED';
}

const ORDER = { BEHIND: 0, ON_TRACK: 1, REACHED: 2 } as const;
/** Trente jours nets de part société par mois, onze mois au plus : mêmes constantes que le serveur. */
const NET_DAYS_PER_MONTH = 30;
const MAX_MONTHS = 11;

export function sessionMonths(start: string | null | undefined, end: string | null | undefined): number {
  if (!start || !end) return 0;
  const months = (Number(end.slice(0, 4)) - Number(start.slice(0, 4))) * 12
    + Number(end.slice(5, 7)) - Number(start.slice(5, 7)) + 1;
  return Math.min(MAX_MONTHS, Math.max(0, months));
}

/**
 * Même règle que le serveur : atteint si le disponible couvre le prix, à jour si le solde prévisionnel (net de la
 * part société, et au moins égal au disponible) le couvre, sinon en retard. L'historique des mises n'est pas sur le
 * téléphone : la mise actuelle vaut pour toute la session.
 */
/** Manque prévu à l'adhésion (RG-28), même calcul que le suivi des packs. */
export function packShortfall(price: number, dailyStake: number, endDate: string | null | undefined, today: Date): number {
  const from = `${today.getFullYear()}-${String(today.getMonth() + 1).padStart(2, '0')}-01`;
  return endDate ? Math.max(0, price - dailyStake * NET_DAYS_PER_MONTH * sessionMonths(from, endDate)) : 0;
}

/** « Riz : riz thaïlandais » pour les postes à plusieurs articles des packs suivis. */
export function packChoiceSummary(
  member: { packsJson?: string | null },
  itemsByPack: Map<string, PackSlotSource[]>
): string {
  return parseMemberPacks(member)
    .flatMap(pack => packSlots(itemsByPack.get(pack.packUid) ?? [], pack.choices))
    .map(slot => `${slot.slotLabel} : ${slot.variants.find(v => v.articleUid === slot.articleUid)?.articleName ?? ''}`)
    .join(' · ');
}

export function buildMyPackRows(
  members: MyPackSource[],
  startDate: string | null | undefined,
  endDate: string | null | undefined
): MyPackRow[] {
  return members
    .filter(m => !!m.packName && Number(m.packPrice) > 0)
    .map(m => {
      const price = Number(m.packPrice);
      const available = Number(m.availableContribution ?? 0);
      const registered = m.registrationDate?.slice(0, 10);
      const from = registered && startDate && registered > startDate.slice(0, 10) ? registered : startDate;
      const projected = Math.max(
        available,
        Number(m.dailyStake ?? 0) * NET_DAYS_PER_MONTH * sessionMonths(from, endDate)
      );
      const status: MyPackRow['status'] = available >= price ? 'REACHED' : projected >= price ? 'ON_TRACK' : 'BEHIND';
      return {
        memberId: m.id,
        clientName: m.clientName || 'Client',
        packName: m.packName as string,
        price,
        available,
        projected,
        shortfall: Math.max(0, price - projected),
        status
      };
    })
    .sort((a, b) => ORDER[a.status] - ORDER[b.status] || b.shortfall - a.shortfall);
}
