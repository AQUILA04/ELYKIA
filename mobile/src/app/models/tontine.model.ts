/** Libellé affiché au commercial et sur les reçus remis au client. */
export function tontineFrequencyLabel(frequency?: string): string {
    const labels: { [key: string]: string } = { DAILY: 'Quotidien', WEEKLY: 'Hebdomadaire', MONTHLY: 'Mensuel' };
    return frequency ? labels[frequency] || frequency : 'Non défini';
}

export interface TontineSession {
    id: string;
    name?: string;
    code?: string;
    kind?: 'ANNUAL' | 'EXTRA';
    year: number;
    startDate: string;
    endDate: string;
    status: 'ACTIVE' | 'CLOSED' | 'ENDED' | 'PENDING';
    memberCount: number;
    totalCollected: number;
    /** Réajustement de la part société : obligatoire, facultatif ou aucun (DISABLED par défaut). */
    societyShareAdjustmentMode?: TontineSocietyShareAdjustmentMode | null;
    membershipFeeStaff?: number;
    membershipFeeCustomerSpace?: number;
    isSync: boolean;
    syncDate?: string;
    syncHash?: string;
}

export type TontineSocietyShareAdjustmentMode = 'MANDATORY' | 'OPTIONAL' | 'DISABLED';

/** Mode de réajustement d'une session (Aucun si absent : ancienne session ou session pas encore relue). */
export function societyShareModeOf(session: { societyShareAdjustmentMode?: string | null } | null | undefined): TontineSocietyShareAdjustmentMode {
    const mode = String(session?.societyShareAdjustmentMode || '').toUpperCase();
    return mode === 'MANDATORY' || mode === 'OPTIONAL' ? mode : 'DISABLED';
}

export interface TontineMember {
    id: string;
    /** Identifiant serveur du membre ; `id` est l'identifiant local (UUID) depuis la synchro v2. */
    serverId?: number | string | null;
    tontineSessionId: string;
    clientId: string;
    commercialUsername: string;
    totalContribution: number;
    deliveryStatus: 'PENDING' | 'VALIDATED' | 'DELIVERED' | 'SETTLED_NO_DELIVERY' | string;
    registrationDate: string;
    isLocal: boolean;
    isSync: boolean;
    syncDate?: string;
    syncHash?: string;
    frequency?: 'DAILY' | 'WEEKLY' | 'MONTHLY';
    amount?: number;
    membershipFeeAmount?: number;
    membershipFeeSource?: string | null;
    membershipFeeConfirmed?: boolean;
    notes?: string;
    clientName?: string;
    updateScope?: 'GLOBAL' | 'CURRENT_AND_FUTURE' | 'FUTURE_ONLY';
    operationConsentCode?: string;
    societyShare?: number;
    availableContribution?: number;
    validatedMonths?: number;
    currentMonthDays?: number;
    /** Part société saisie (réajustement) ; null = calcul automatique. */
    societyShareOverride?: number | null;
    /** AUTO | CONFIRMED (saisie conforme) | ADJUSTED (saisie différente). */
    societyShareStatus?: 'AUTO' | 'CONFIRMED' | 'ADJUSTED' | null;
    /** Validée ou corrigée par le chef de recouvrement : la saisie du commercial est refusée. */
    societyShareLocked?: boolean;
    /** Part calculée par le système (serveur), avant toute saisie. */
    societyShareComputed?: number | null;
    tontinePackId?: number | null;
    formulaType?: string | null;
    packName?: string | null;
    packPrice?: number | null;
    /** Packs suivis, au format `MemberPack[]` sérialisé. */
    packsJson?: string | null;
}

export interface TontineMemberView extends TontineMember {
    clientPhone: string;
    clientQuarter?: string;
    /** Photos de profil du client (chemins locaux ou marqueurs MinIO). */
    clientProfilPhoto?: string | null;
    clientProfilPhotoThumbUrl?: string | null;
    clientProfilPhotoUrl?: string | null;
    hasPaidToday?: boolean;
    /** Une commande ou une remise est enregistrée sur ce téléphone pour le membre. */
    hasOrder?: boolean;
}

export interface TontineCollection {
    id: string;
    tontineMemberId: string;
    amount: number;
    collectionDate: string;
    cotisationDate?: string | null;
    receivedOn?: string | null;
    commercialUsername?: string;
    isLocal: boolean;
    isSync: boolean;
    syncDate?: string;
    syncHash?: string;
    isDeliveryCollection?: boolean;
    deliveryClientReference?: string | null;
    clientName?: string;
    clientQuarter?: string;
    memberUniqueId?: string;
    notes?: string;
    operationConsentCode?: string;
    confirmedAmount?: number;
    societyShareAmount?: number;
    contributionMonth?: string;
    advanceToNextMonth?: boolean;
    cancelRequestPending?: boolean;
}

export interface TontineCollectionView extends TontineCollection {
    clientName: string;
    clientQuarter?: string;
}

export interface TontineDeliveryItem {
    id: string;
    tontineDeliveryId: string;
    articleId: string;
    quantity: number;
    unitPrice: number;
    totalPrice: number;
    articleName?: string;
    salePackMode?: string;
    packCount?: number;
    unitsPerPack?: number;
    packLabel?: string;
    substitutedFromArticleId?: number | null;
}

export type TontineDeliveryStatus = 'PENDING' | 'VALIDATED' | 'DELIVERED' | 'CANCELLED';

/** Mode choisi à la création : commande (PENDING) vs livraison immédiate (DELIVERED). */
export type TontineDeliveryCreationMode = 'ORDER' | 'DIRECT';

export interface TontineDelivery {
    id: string;
    reference?: string;
    authenticityCode?: string;
    /** Date de livraison prévue (AAAA-MM-JJ), choisie à la commande ; facultative. */
    plannedDeliveryDate?: string | null;
    tontineMemberId: string;
    commercialUsername: string;
    requestDate: string;
    deliveryDate?: string;
    totalAmount: number;
    status: TontineDeliveryStatus;
    items?: TontineDeliveryItem[];
    isLocal: boolean;
    isSync: boolean;
    syncDate?: string;
    syncHash?: string;
    clientName?: string;
    operationConsentCode?: string;
    /** True when create was already synced as PENDING and local mark-as-delivered still needs PATCH /deliver. */
    needsDeliverSync?: boolean;
    /** Articles ou date prévue modifiés hors ligne sur une commande déjà synchronisée : PUT /items à envoyer. */
    needsItemsSync?: boolean;
    /** Non persisté : la saisie a été ajoutée par le serveur à une commande déjà enregistrée. */
    mergedIntoExisting?: boolean;
    /** Part société réelle saisie pendant la commande : envoyée avec elle, appliquée avant le plafond. */
    declaredSocietyShare?: number | null;
    societyShareReference?: string | null;
    societyShareComment?: string | null;
}

export interface TontineDeliveryView extends TontineDelivery {
    clientName: string;
    clientQuarter?: string;
}

export interface TontineStock {
    id: string;
    commercial: string;
    creditId?: string;
    articleId: string;
    articleName?: string;
    unitPrice: number;
    totalQuantity: number;
    availableQuantity: number;
    distributedQuantity: number;
    year: number;
    tontineSessionId: string;
}
