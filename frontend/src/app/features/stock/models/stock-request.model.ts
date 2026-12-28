export enum StockRequestStatus {
  CREATED = 'CREATED',
  VALIDATED = 'VALIDATED',
  DELIVERED = 'DELIVERED',
  CANCELLED = 'CANCELLED',
  REFUSED = 'REFUSED'
}

export interface StockRequestSaleLine {
  salePackMode?: 'UNIT' | 'WHOLESALE' | 'HALF_WHOLESALE' | 'CUSTOM' | null;
  packLabel?: string | null;
  packCount?: number | null;
  unitsPerPack?: number | null;
  packPrice?: number | null;
  lineAmount?: number | null;
}

export interface StockRequestItem {
  id?: number;
  article: any; // Article entity
  quantity: number;
  unitPrice?: number;
  purchasePrice?: number;
  itemName?: string;
  /** Présent sur une demande tontine issue de commandes. Plusieurs lignes du même article sont possibles. */
  saleLine?: StockRequestSaleLine | null;
}

export interface StockRequestListItem {
  id?: number;
  reference?: string;
  collector?: string;
  requestDate?: string;
  validationDate?: string;
  deliveryDate?: string;
  status?: StockRequestStatus;
  linkedOrderReferences?: string[];
  cashSaleReference?: string;
  ageDays?: number | null;
}

export interface StockRequest {
  id?: number;
  reference?: string;
  collector?: string;
  requestDate?: string;
  validationDate?: string;
  deliveryDate?: string;
  status?: StockRequestStatus;
  items?: StockRequestItem[];
  totalCreditSalePrice?: number;
  /** Présent sur le détail tontine (même écran, autre API). */
  totalSalePrice?: number;
  totalPurchasePrice?: number;
  accountingDate?: string;
  month?: number;
  year?: number;
  note?: string;
  linkedOrderReferences?: string[];
  linkedOrders?: LinkedTontineOrder[];
  cashSaleReference?: string;
  agencyId?: number | null;
}

export interface LinkedTontineOrder {
  id: number;
  reference?: string | null;
  clientName?: string | null;
  status?: string | null;
  plannedDeliveryDate?: string | null;
  totalAmount?: number | null;
}

export interface StockRequestCreateDto {
  request: StockRequest;
  forNextMonth?: boolean;
}

export interface PartialDeliveryResponseDTO {
    deliveryType: 'FULL' | 'PARTIAL';
    deliveredRequestId: number;
    deliveredRequestReference: string;
    deliveredItems: DeliveredItemDTO[];
    pendingItems: PendingItemDTO[];
    pendingRequestId?: number;
    pendingRequestReference?: string;
}

export interface DeliveredItemDTO {
    itemName: string;
    quantity: number;
    unitPrice: number;
}

export interface PendingItemDTO {
    itemName: string;
    requestedQuantity: number;
    availableQuantity: number;
    unitPrice: number;
}
