/** « Mes packs » : avancement de chaque membre en pack, calculé sur les données du téléphone. */
export interface MyPackSource {
  id: string;
  clientName?: string | null;
  packName?: string | null;
  packPrice?: number | null;
  dailyStake?: number | null;
  availableContribution?: number | null;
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

/**
 * Même règle que le serveur : atteint si le disponible couvre le prix, à jour si le disponible augmenté des mises
 * restantes jusqu'à la fin de session le couvre, sinon en retard. L'estimation locale ignore la part société.
 */
export function buildMyPackRows(members: MyPackSource[], endDate: string | null | undefined, today: Date): MyPackRow[] {
  const end = endDate ? new Date(`${endDate.slice(0, 10)}T00:00:00`) : null;
  const start = new Date(today.getFullYear(), today.getMonth(), today.getDate());
  const daysLeft = end ? Math.max(0, Math.round((end.getTime() - start.getTime()) / 86_400_000)) : 0;

  return members
    .filter(m => !!m.packName && Number(m.packPrice) > 0)
    .map(m => {
      const price = Number(m.packPrice);
      const available = Number(m.availableContribution ?? 0);
      const projected = available + Number(m.dailyStake ?? 0) * daysLeft;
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
