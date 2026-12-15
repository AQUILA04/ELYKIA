export enum StockRequestStatus {
  CREATED = 'CREATED',
  VALIDATED = 'VALIDATED',
  DELIVERED = 'DELIVERED',
  CANCELLED = 'CANCELLED',
  REFUSED = 'REFUSED'
}

export interface StockTontineRequestItem {
  id?: number;
  article: any; // Article entity
  quantity: number;
  unitPrice?: number;
  purchasePrice?: number;
  itemName?: string;
  saleLine?: {
    salePackMode?: 'UNIT' | 'WHOLESALE' | 'HALF_WHOLESALE' | 'CUSTOM' | null;
    packLabel?: string | null;
    packCount?: number | null;
    unitsPerPack?: number | null;
    packPrice?: number | null;
    lineAmount?: number | null;
  } | null;
}

export interface StockTontineRequestListItem {
  id?: number;
  reference?: string;
  collector?: string;
  requestDate?: string;
  validationDate?: string;
  deliveryDate?: string;
  status?: StockRequestStatus;
  linkedOrderCount?: number;
}

export interface StockTontineRequest {
  id?: number;
  reference?: string;
  collector?: string;
  requestDate?: string;
  validationDate?: string;
  deliveryDate?: string;
  status?: StockRequestStatus;
  items?: StockTontineRequestItem[];
  totalSalePrice?: number;
  totalPurchasePrice?: number;
  accountingDate?: string;
}
