export class AdvancedSearchTypes {
}

// Types et interfaces pour la recherche avancée

export enum ClientType {
  CLIENT = 'CLIENT',
  PROMOTER = 'PROMOTER'
}

export enum OperationType {
  CREDIT = 'CREDIT',
  TONTINE = 'TONTINE',
  CASH = 'CASH'
}

export enum CreditStatus {
  CREATED = 'CREATED',
  VALIDATED = 'VALIDATED',
  INPROGRESS = 'INPROGRESS',
  DELIVERED = 'DELIVERED',
  ENDED = 'ENDED',
  SETTLED = 'SETTLED',
  /** @deprecated fusion de crédits supprimée ; valeur historique en lecture seule. */
  MERGED = 'MERGED',
  CANCELLED = 'CANCELLED'
}

export interface CreditSearchDto {
  keyword?: string;
  searchByReference?: boolean;
  clientType?: ClientType | null;
  type?: OperationType | null;
  status?: CreditStatus | null;
  commercial?: string | null;
  carnetVerified?: boolean | null;
}

export interface SearchOption {
  value: string | null;
  label: string;
}

// Options pour les dropdowns
export const CLIENT_TYPE_OPTIONS: SearchOption[] = [
  { value: null, label: 'Tous les types' },
  { value: ClientType.CLIENT, label: 'Client' },
  { value: ClientType.PROMOTER, label: 'Commercial' }
];

export const OPERATION_TYPE_OPTIONS: SearchOption[] = [
  { value: null, label: 'Tous les types' },
  { value: OperationType.CREDIT, label: 'Vente à crédit' },
  { value: OperationType.TONTINE, label: 'Tontine' },
  { value: OperationType.CASH, label: 'Cash' }
];

export const STATUS_OPTIONS: SearchOption[] = [
  { value: null, label: 'Tous les statuts' },
  { value: CreditStatus.CREATED, label: 'Créé' },
  { value: CreditStatus.INPROGRESS, label: 'En cours' },
  { value: CreditStatus.SETTLED, label: 'Réglé' }
];

export const CARNET_STATUS_OPTIONS: SearchOption[] = [
  { value: null, label: 'Tous les carnets' },
  { value: 'true', label: 'Carnet vérifié' },
  { value: 'false', label: 'Carnet non vérifié' }
];
