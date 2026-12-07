/** Part société saisie (montant de l'année et note d'observation facultative). */
export interface SocietyShareInput {
  amount: number;
  comment: string | null;
}

/** Total cotisé hors collectes de livraison (base de la part société). */
export function regularContributionOf(collections: Array<{ amount?: number; isDeliveryCollection?: boolean }>): number {
  return collections
    .filter(collection => !collection.isDeliveryCollection)
    .reduce((sum, collection) => sum + (collection.amount || 0), 0);
}

/**
 * Total cotisé hors livraison, complété par l'instantané du membre (net + part - collectes de livraison)
 * quand l'historique local des collectes est partiel : même base que le calcul du solde.
 */
export function regularContributionWithSnapshot(
  member: { availableContribution?: number | null; societyShare?: number | null },
  collections: Array<{ amount?: number; isDeliveryCollection?: boolean }>
): number {
  const local = regularContributionOf(collections);
  const net = member.availableContribution;
  const share = member.societyShare;
  if (typeof net !== 'number' || typeof share !== 'number' || !isFinite(net) || !isFinite(share)) {
    return local;
  }
  const topUps = collections
    .filter(collection => collection.isDeliveryCollection)
    .reduce((sum, collection) => sum + (collection.amount || 0), 0);
  return Math.max(local, net + share - topUps);
}
