export interface TontineRequestItemPayload {
  article: { id: number };
  quantity: number;
}

export interface CreateTontineRequestPayload {
  collector?: string;
  requestDate?: string;
  clientRequestId?: string;
  items: TontineRequestItemPayload[];
}

export interface StockTontineRequest {
  id: number;
  reference?: string;
  collector?: string;
  status: string;
  requestDate?: string;
  totalSalePrice?: number;
  totalPurchasePrice?: number;
  items?: TontineRequestItemPayload[];
  linkedOrderCount?: number;
  linkedOrders?: {
    deliveryId: number;
    memberId?: number | null;
    reference: string;
    clientName?: string | null;
    status?: string | null;
    plannedDeliveryDate?: string | null;
  }[];
}
