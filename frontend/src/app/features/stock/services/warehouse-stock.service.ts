import { Injectable } from '@angular/core';
import { HttpClient, HttpParams } from '@angular/common/http';
import { Observable } from 'rxjs';
import { map } from 'rxjs/operators';
import { environment } from '@env/environment';
import { saveDownload } from '../utils/stock-download';

export interface WarehousePositionRow {
  id: number | null;
  agencyId: number;
  articleId: number;
  articleCode: string | null;
  articleName: string;
  onHandQuantity: number;
  reservedQuantity: number;
  availableQuantity: number;
  shortageQuantity: number;
  purchasePrice: number;
  sellingPrice: number;
  creditSalePrice: number;
}

export interface SupplierRestockLine {
  index: number;
  articleId: number;
  articleCode: string | null;
  articleName: string;
  creditRequestedQty: number;
  tontineRequestedQty: number;
  totalRequestedQty: number;
  warehouseOnHandQty: number;
  alreadyReservedForRequestsQty: number;
  warehouseAvailableQty: number;
  quantityToOrder: number;
  unitPurchasePrice: number;
  estimatedTotalCost: number;
  requestReferences: string[];
  requestingCommercials: string[];
}

export interface SupplierRestockOrder {
  agencyId: number;
  agencyName: string;
  activityFilter: string;
  generationDate: string;
  totalArticlesToOrder: number;
  totalUnitsRequested: number;
  totalUnitsToOrder: number;
  totalEstimatedCost: number;
  lines: SupplierRestockLine[];
}

export interface LotLifecycleTrace {
  lotId: number;
  lotCode: string;
  agencyId: number | null;
  parentLotId: number | null;
  articleId: number | null;
  articleCode: string | null;
  articleName: string;
  sourceType: string;
  receptionReference: string | null;
  entryDate: string;
  unitPurchasePrice: number;
  unitSalePrice: number | null;
  initialQuantity: number;
  remainingInThisLot: number;
  totalInWarehouses: number;
  totalWithCommercials: number;
  totalLiquidatedToClients: number;
  totalLostOrAdjusted: number;
  conservationInvariantHolds: boolean;
  childTransferLots: Array<{
    childLotId: number;
    childLotCode: string;
    targetAgencyId: number | null;
    quantityTransferred: number;
    remainingInChildWarehouse: number;
    withCommercialsFromChild: number;
    liquidatedFromChild: number;
    lostOrAdjustedFromChild: number;
  }>;
  commercialAllocations: Array<{
    commercialLayerId: number;
    commercialUsername: string;
    activityType: string;
    quantityAllocated: number;
    quantityRemainingWithCommercial: number;
    unitPurchaseCost: number;
    effectiveSalePrice: number | null;
    acquiredAt: string;
    liquidations: Array<{
      movementId: number;
      movementType: string;
      quantity: number;
      unitPurchaseCost: number;
      unitSalePrice: number | null;
      referenceType: string | null;
      referenceId: number | null;
      referenceCode: string | null;
      accountingDate: string | null;
      performedBy: string | null;
    }>;
  }>;
  directLiquidations: Array<{
    consumptionId: number;
    movementType: string;
    quantity: number;
    unitPurchasePrice: number;
    sourceType: string | null;
    sourceId: number | null;
  }>;
}

export type WarehouseTransferStatus =
  | 'CREATED'
  | 'VALIDATED'
  | 'SHIPPED'
  | 'RECEIVED'
  | 'RECEIVED_WITH_DISCREPANCY'
  | 'CANCELLED';

export interface WarehouseTransferItem {
  id: number;
  articleId: number;
  articleName: string;
  quantityRequested: number;
  quantityShipped: number;
  quantityReceived: number;
  discrepancyQuantity?: number;
  discrepancyReason?: string | null;
  averageUnitCost?: number;
}

export type TransferDirection = 'ALL' | 'IN' | 'OUT';

export interface TransferKpis {
  inTransitCount: number;
  inTransitUnits: number;
  inTransitValue: number;
  discrepancyCount30d: number;
  discrepancyUnits30d: number;
  discrepancyValue30d: number;
}

export interface TransferReceiptLine {
  itemId: number;
  quantityReceived: number;
  reason?: string | null;
}

export interface WarehouseStockTransfer {
  id: number;
  reference: string;
  sourceAgencyId: number;
  targetAgencyId: number;
  sourceAgencyName?: string | null;
  targetAgencyName?: string | null;
  status: WarehouseTransferStatus;
  note?: string;
  createdBy: string;
  createdAt: string;
  validatedBy?: string;
  validatedAt?: string;
  shippedBy?: string;
  shippedAt?: string;
  receivedBy?: string;
  receivedAt?: string;
  items: WarehouseTransferItem[];
}

export interface CreateTransferPayload {
  sourceAgencyId: number;
  targetAgencyId: number;
  note?: string;
  items: Array<{ articleId: number; quantity: number }>;
}

@Injectable({
  providedIn: 'root',
})
export class WarehouseStockService {
  private readonly baseUrl = `${environment.apiUrl}/api/v2/warehouse-stocks`;

  constructor(private http: HttpClient) {}

  getPositions(agencyId?: number | null): Observable<WarehousePositionRow[]> {
    let params = new HttpParams();
    if (agencyId != null) {
      params = params.set('agencyId', String(agencyId));
    }
    return this.http
      .get<{ data: WarehousePositionRow[] }>(`${this.baseUrl}/positions`, { params })
      .pipe(map((res) => res?.data ?? []));
  }

  getRestockOrder(agencyId?: number | null, activityType = 'ALL'): Observable<SupplierRestockOrder> {
    let params = new HttpParams().set('activityType', activityType);
    if (agencyId != null) {
      params = params.set('agencyId', String(agencyId));
    }
    return this.http
      .get<{ data: SupplierRestockOrder }>(`${this.baseUrl}/restock-order`, { params })
      .pipe(map((res) => res.data));
  }

  downloadRestockOrderPdf(agencyId?: number | null, activityType = 'ALL'): Observable<Blob> {
    let params = new HttpParams().set('activityType', activityType);
    if (agencyId != null) {
      params = params.set('agencyId', String(agencyId));
    }
    return this.http.get(`${this.baseUrl}/restock-order/pdf`, {
      params,
      responseType: 'blob',
    });
  }

  /** Bon de transfert inter-agences en PDF (sans prix), téléchargé avec le jeton. */
  downloadTransferPdf(transferId: number, reference?: string): Observable<void> {
    return this.http
      .get(`${this.baseUrl}/transfers/${transferId}/pdf`, { responseType: 'blob', observe: 'response' })
      .pipe(map((response) => saveDownload(response, `TRF-${reference ?? transferId}.pdf`)));
  }

  listLotTraces(agencyId?: number | null, articleId?: number | null): Observable<LotLifecycleTrace[]> {
    let params = new HttpParams();
    if (agencyId != null) {
      params = params.set('agencyId', String(agencyId));
    }
    if (articleId != null) {
      params = params.set('articleId', String(articleId));
    }
    return this.http
      .get<{ data: LotLifecycleTrace[] }>(`${this.baseUrl}/lots/trace`, { params })
      .pipe(map((res) => res?.data ?? []));
  }

  getLotTrace(lotId: number): Observable<LotLifecycleTrace> {
    return this.http
      .get<{ data: LotLifecycleTrace }>(`${this.baseUrl}/lots/${lotId}/trace`)
      .pipe(map((res) => res.data));
  }

  searchTransfers(
    agencyId?: number | null,
    status?: WarehouseTransferStatus | '',
    page = 0,
    size = 20,
    direction: TransferDirection = 'ALL'
  ): Observable<{ content: WarehouseStockTransfer[]; totalElements: number; totalPages: number }> {
    let params = new HttpParams().set('page', String(page)).set('size', String(size)).set('direction', direction);
    if (agencyId != null) {
      params = params.set('agencyId', String(agencyId));
    }
    if (status) {
      params = params.set('status', status);
    }
    return this.http
      .get<{
        data: {
          content: WarehouseStockTransfer[];
          totalElements?: number;
          totalPages?: number;
          page?: { totalElements: number; totalPages?: number };
        };
      }>(
        `${this.baseUrl}/transfers`,
        { params }
      )
      .pipe(
        map((res) => ({
          content: res?.data?.content ?? [],
          totalElements: res?.data?.page?.totalElements ?? res?.data?.totalElements ?? 0,
          totalPages: res?.data?.page?.totalPages ?? res?.data?.totalPages ?? 1,
        }))
      );
  }

  createTransfer(payload: CreateTransferPayload): Observable<WarehouseStockTransfer> {
    return this.http
      .post<{ data: WarehouseStockTransfer }>(`${this.baseUrl}/transfers`, payload)
      .pipe(map((res) => res.data));
  }

  validateTransfer(transferId: number): Observable<WarehouseStockTransfer> {
    return this.http
      .post<{ data: WarehouseStockTransfer }>(`${this.baseUrl}/transfers/${transferId}/validate`, {})
      .pipe(map((res) => res.data));
  }

  shipTransfer(transferId: number): Observable<WarehouseStockTransfer> {
    return this.http
      .post<{ data: WarehouseStockTransfer }>(`${this.baseUrl}/transfers/${transferId}/ship`, {})
      .pipe(map((res) => res.data));
  }

  /** Réception : sans lignes, tout l'expédié est reçu ; avec lignes, l'écart part en litige (motif obligatoire). */
  receiveTransfer(transferId: number, lines: TransferReceiptLine[] = []): Observable<WarehouseStockTransfer> {
    return this.http
      .post<{ data: WarehouseStockTransfer }>(`${this.baseUrl}/transfers/${transferId}/receive`, lines.length ? { lines } : {})
      .pipe(map((res) => res.data));
  }

  getTransferKpis(agencyId?: number | null): Observable<TransferKpis> {
    let params = new HttpParams();
    if (agencyId != null) {
      params = params.set('agencyId', String(agencyId));
    }
    return this.http
      .get<{ data: TransferKpis }>(`${this.baseUrl}/transfers/kpis`, { params })
      .pipe(map((res) => res.data));
  }

  cancelTransfer(transferId: number): Observable<WarehouseStockTransfer> {
    return this.http
      .post<{ data: WarehouseStockTransfer }>(`${this.baseUrl}/transfers/${transferId}/cancel`, {})
      .pipe(map((res) => res.data));
  }
}
