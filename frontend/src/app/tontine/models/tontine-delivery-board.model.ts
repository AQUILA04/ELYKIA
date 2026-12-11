/** Étape d'un membre dans le board de pilotage des livraisons (même énumération que le backend). */
export type BoardStage = 'NO_ORDER' | 'ORDERED' | 'REQUESTED' | 'WITH_COMMERCIAL' | 'DELIVERED';

/** Filtre de la liste de membres : une étape, ou REMAINING (tous sauf livrés) / DIRECT (livraisons directes). */
export type BoardMemberFilter = BoardStage | 'REMAINING' | 'DIRECT';

/** Catégories téléchargeables en PDF. */
export type BoardPdfSection =
  | 'SUMMARY' | 'COMMERCIALS' | 'REQUESTS' | 'ARTICLES'
  | 'REMAINING' | 'NO_ORDER' | 'ORDERED' | 'REQUESTED' | 'WITH_COMMERCIAL' | 'DELIVERED' | 'DIRECT';

export interface BoardTotals {
  members: number;
  orders: number;
  ordersInRequest: number;
  ordersSortedOut: number;
  requestsServed: number;
  sortedOutAmount: number;
  inHandAmount: number;
  membersDelivered: number;
  membersDeliveredDirect: number;
  deliveredAmount: number;
  deliveredDirectAmount: number;
  sessionTotal: number;
  societyShareTotal: number;
  societyShareAcquired: number;
}

export interface BoardStageStat {
  stage: BoardStage;
  count: number;
  amount: number;
  societyShare: number;
  direct: boolean;
}

export interface BoardAlerts {
  staleWithCommercial: number;
  requestsToValidate: number;
  ordersWithoutRequest: number;
  plannedToday: number;
}

export interface BoardCommercialStat {
  commercial: string;
  members: number;
  orders: number;
  inRequest: number;
  sortedOut: number;
  delivered: number;
  deliveredDirect: number;
  inHand: number;
  deliveredAmount: number;
  societyShareAcquired: number;
  deliveryRate: number;
}

export interface BoardRequestStat {
  id: number;
  reference: string;
  status: 'CREATED' | 'VALIDATED' | 'DELIVERED';
  commercial: string;
  requestDate: string | null;
  orders: number;
  amount: number;
}

export interface BoardArticleStat {
  article: string;
  sortedOut: number;
  delivered: number;
}

export interface BoardRhythm {
  days: { day: string; delivered: number }[];
  averagePerDay: number;
  remaining: number;
  estimatedEnd: string | null;
}

export interface TontineDeliveryBoardSummary {
  year: number;
  sessionStatus: string;
  commercial: string | null;
  localities: string[];
  totals: BoardTotals;
  stages: BoardStageStat[];
  alerts: BoardAlerts;
  commercials: BoardCommercialStat[];
  requests: BoardRequestStat[];
  requestCount: number;
  articles: BoardArticleStat[];
  rhythm: BoardRhythm;
}

export interface TontineDeliveryBoardMember {
  memberId: number;
  clientId: number;
  clientCode: string | null;
  clientName: string;
  phone: string | null;
  quarter: string | null;
  commercial: string | null;
  stage: BoardStage;
  direct: boolean;
  amount: number;
  availableContribution: number;
  societyShare: number;
  plannedDeliveryDate: string | null;
  deliveryDate: string | null;
  deliveryReference: string | null;
  requestReference: string | null;
  requestStatus: 'CREATED' | 'VALIDATED' | 'DELIVERED' | null;
  daysWithCommercial: number | null;
}

export interface BoardPage<T> {
  content: T[];
  totalElements: number;
  totalPages: number;
  number: number;
}

export interface BoardFilters {
  commercial: string | null;
  locality: string | null;
  search: string;
  /** Livraison prévue à partir de ce jour (AAAA-MM-JJ, inclus). */
  plannedFrom?: string | null;
  /** Livraison prévue jusqu'à ce jour (AAAA-MM-JJ, inclus). */
  plannedTo?: string | null;
}

export const BOARD_STALE_DAYS = 7;

export const BOARD_STAGE_LABELS: Record<BoardMemberFilter, string> = {
  NO_ORDER: 'Pas de commande',
  ORDERED: 'Commandé, stock non demandé',
  REQUESTED: 'Stock demandé',
  WITH_COMMERCIAL: 'Chez le commercial',
  DELIVERED: 'Livré',
  REMAINING: 'Restent à livrer',
  DIRECT: 'Livraisons directes'
};

export const BOARD_PDF_SECTIONS: { section: BoardPdfSection; label: string; group: 'synthese' | 'membres' }[] = [
  { section: 'SUMMARY', label: 'Synthèse des livraisons', group: 'synthese' },
  { section: 'COMMERCIALS', label: 'Avancement par commercial', group: 'synthese' },
  { section: 'REQUESTS', label: 'Demandes de sortie', group: 'synthese' },
  { section: 'ARTICLES', label: 'Marchandises sorties et remises', group: 'synthese' },
  { section: 'REMAINING', label: 'Membres restant à livrer', group: 'membres' },
  { section: 'NO_ORDER', label: 'Membres sans commande', group: 'membres' },
  { section: 'ORDERED', label: 'Commandes sans demande de sortie', group: 'membres' },
  { section: 'REQUESTED', label: 'Stock demandé, pas encore sorti', group: 'membres' },
  { section: 'WITH_COMMERCIAL', label: 'Marchandise chez le commercial', group: 'membres' },
  { section: 'DELIVERED', label: 'Membres livrés', group: 'membres' },
  { section: 'DIRECT', label: 'Livraisons directes', group: 'membres' }
];
