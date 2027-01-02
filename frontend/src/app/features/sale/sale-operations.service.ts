import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable, map } from 'rxjs';
import { environment } from '@env/environment';
import { ElyPage } from '@shared/models/ely-page.model';

/** Enveloppe des API v1 ({@code ResponseUtil.successResponse}). */
interface ApiEnvelope<T> {
  status?: string;
  statusCode?: number;
  message?: string;
  data: T;
}

interface SpringPageMeta {
  totalElements?: number;
  totalPages?: number;
  number?: number;
  size?: number;
}

/** Page Spring : métadonnées sous {@code page} (VIA_DTO) ou, pour d'anciennes enveloppes, à la racine. */
interface SpringPage<T> extends SpringPageMeta {
  content?: T[];
  page?: SpringPageMeta;
}

export function toElyPage<T>(page: SpringPage<T> | null | undefined, fallbackSize = 20): ElyPage<T> {
  const meta: SpringPageMeta = page?.page ?? page ?? {};
  return {
    content: page?.content ?? [],
    page: {
      size: meta.size ?? fallbackSize,
      number: meta.number ?? 0,
      totalElements: meta.totalElements ?? 0,
      totalPages: meta.totalPages ?? 0,
    },
  };
}

export interface ClientOption {
  id: number;
  code?: string;
  firstname?: string;
  lastname?: string;
  fullName?: string;
  phone?: string;
  collector?: string;
}

export interface ClientAdhesionView {
  adhesionType: 'PERSONAL' | 'BUSINESS' | 'EVENT';
  status: string;
  balance: number;
  creditCeiling: number;
}

export interface CommercialStockLine {
  articleId: number;
  articleName: string;
  commercialName: string;
  sellingPrice: number;
  creditSalePrice: number;
  quantityRemaining: number;
}

export interface DistributionRequest {
  clientId: number;
  advance: number;
  dailyStake?: number;
  creditPurpose: 'PERSONAL' | 'BUSINESS' | 'EVENT';
  reference: string;
  articles: { articleEntries: { articleId: number; quantity: number; substitutedFromArticleId?: number | null }[] };
}

export interface SaleClosingItem {
  id: number;
  reference: string;
  clientName: string | null;
  commercial: string | null;
  expectedEnd: string;
  dailyStake: number;
  remaining: number;
}

export interface RecoveryRow {
  id: number;
  reference: string;
  creditReference: string;
  clientName: string;
  commercial: string;
  amount: number;
  totalAmountRemaining: number;
  creationDate: string;
}

export interface RecoverySummary {
  totalMises: number;
  totalMontant: number;
}

export interface SoldArticleRow {
  articleId: number;
  articleName: string;
  totalQuantity: number;
  commercial: string;
  unitPrice: number;
  totalAmount: number;
}

export interface SoldArticlesResult extends ElyPage<SoldArticleRow> {
  totalAmount: number;
}

export interface TransferSummary {
  creditCount: number;
  totalSalesAmount: number;
  totalPaidAtTransfer: number;
  totalRemainingAtTransfer: number;
}

export interface TransferRow {
  historyId: number;
  creditId: number;
  creditReference: string;
  creditStatus: string;
  clientName: string;
  oldCollector: string;
  newCollector: string;
  totalAmount: number;
  currentAmountRemaining: number;
  changeDate: string;
  operatedBy: string;
}

export interface StakeHistoryRow {
  oldDailyStake: number;
  newDailyStake: number;
  changeDate: string;
  author?: string;
  amountRemaining?: number;
}

export interface FormerRow {
  id: number;
  reference?: string;
  name: string;
  phone?: string;
  amount: number;
  secondary?: number;
  date?: string | null;
}

export interface FormerDetailLine {
  id: number;
  date: string;
  amount: number;
  reference?: string;
}

export type FormerKind = 'credits' | 'tontine' | 'agency';

export interface CancellationFilter {
  commercialUsername: string;
  startDate: string;
  endDate: string;
}

export interface CancellationPreview {
  totalSalesFound: number;
  eligibleCount: number;
  eligibleAmount: number;
  excludedCount: number;
  excludedAmount: number;
  eligibleSales: { creditId: number; reference: string; clientName: string; saleDate: string; totalAmount: number; articlesSummary: string }[];
  excludedSales: { creditId: number; reference: string; clientName: string; totalAmount: number; paidAmount: number; reason: string }[];
}

export interface CancellationRun {
  id: number;
  commercialUsername: string;
  startDate: string;
  endDate: string;
  status: string;
  cancellationReason: string;
  triggeredBy: string;
  createdDate: string;
  cancelledSalesCount: number;
  cancelledSalesAmount: number;
  excludedSalesCount: number;
  errorMessage?: string;
  files?: { id: number; fileName: string }[];
}

export interface OrderRow {
  id: number;
  orderDate: string;
  status: string;
  totalAmount: number;
  clientName: string;
  commercial: string | null;
  items: { name: string; quantity: number }[];
  hasStockRequest: boolean;
}

export interface ArticleOption {
  id: number;
  name: string;
  creditSalePrice?: number;
}

/**
 * API des fonctionnalités de vente reprises de l'ancien écran « crédit » : saisie et distribution web,
 * échéances, recouvrements, restructuration de mise, articles vendus, transferts, ancien portefeuille,
 * annulation en masse et commandes.
 */
@Injectable({ providedIn: 'root' })
export class SaleOperationsService {
  private readonly http = inject(HttpClient);
  private readonly root = environment.apiUrl;

  searchClients(keyword: string): Observable<ClientOption[]> {
    const params = new HttpParams().set('page', 0).set('size', 10).set('activeOnly', 'true');
    return this.http
      .post<ApiEnvelope<SpringPage<ClientOption>>>(`${this.root}/api/v1/clients/elasticsearch`, { keyword }, { params })
      .pipe(map((res) => res.data?.content ?? []));
  }

  clientAdhesions(clientId: number): Observable<ClientAdhesionView[]> {
    return this.http
      .get<ApiEnvelope<ClientAdhesionView[]>>(`${this.root}/api/v1/clients/${clientId}/adhesions`)
      .pipe(map((res) => res.data ?? []));
  }

  /** Stock vendable du commercial (positions continues CREDIT). */
  commercialStock(collector: string): Observable<CommercialStockLine[]> {
    const params = new HttpParams()
      .set('commercialUsername', collector)
      .set('activityType', 'CREDIT')
      .set('onlyPositive', 'true');
    return this.http
      .get<Array<{
        articleId: number;
        quantityOnHand: number;
        currentSaleUnitPrice?: number | null;
      }>>(`${this.root}/api/v2/commercial-stocks/positions`, { params })
      .pipe(
        map((positions) =>
          (positions ?? []).map((position) => ({
            articleId: position.articleId,
            articleName: `Article ${position.articleId}`,
            commercialName: `Article ${position.articleId}`,
            sellingPrice: position.currentSaleUnitPrice ?? 0,
            creditSalePrice: position.currentSaleUnitPrice ?? 0,
            quantityRemaining: position.quantityOnHand ?? 0,
          })),
        ),
      );
  }

  distribute(request: DistributionRequest): Observable<{ id: number; reference: string }> {
    return this.http.post<{ id: number; reference: string }>(`${this.root}/api/v2/sales/distributions`, request);
  }

  closing(from: string, to: string, page: number, size: number, commercial?: string): Observable<ElyPage<SaleClosingItem>> {
    let params = new HttpParams().set('from', from).set('to', to).set('page', page).set('size', size);
    if (commercial) {
      params = params.set('commercial', commercial);
    }
    return this.http.get<ElyPage<SaleClosingItem>>(`${this.root}/api/v2/sales/closing`, { params });
  }

  recoveries(from: string, to: string, page: number, size: number, collector?: string): Observable<ElyPage<RecoveryRow>> {
    let params = new HttpParams().set('dateFrom', from).set('dateTo', to).set('page', page).set('size', size);
    if (collector) {
      params = params.set('collector', collector);
    }
    return this.http
      .get<ApiEnvelope<SpringPage<RecoveryRow>>>(`${this.root}/api/v1/recouvrements`, { params })
      .pipe(map((res) => toElyPage(res.data, size)));
  }

  recoverySummary(from: string, to: string, collector?: string): Observable<RecoverySummary> {
    let params = new HttpParams().set('dateFrom', from).set('dateTo', to);
    if (collector) {
      params = params.set('collector', collector);
    }
    return this.http
      .get<ApiEnvelope<RecoverySummary>>(`${this.root}/api/v1/recouvrements/summary`, { params })
      .pipe(map((res) => res.data));
  }

  changeDailyStake(creditId: number, dailyStake: number): Observable<unknown> {
    return this.http.patch(`${this.root}/api/v1/credits/change-daily-stake`, { creditId, dailyStake });
  }

  stakeHistory(creditId: number): Observable<StakeHistoryRow[]> {
    return this.http
      .get<ApiEnvelope<StakeHistoryRow[]>>(`${this.root}/api/v1/credits/${creditId}/daily-stake-history`)
      .pipe(map((res) => res.data ?? []));
  }

  soldArticles(filter: { startDate?: string; endDate?: string; commercial?: string }, page: number, size: number): Observable<SoldArticlesResult> {
    const params = new HttpParams().set('page', page).set('size', size);
    return this.http
      .post<ApiEnvelope<SpringPage<SoldArticleRow> & { totalAmount: number }>>(
        `${this.root}/api/v1/credits/articles-vendus/search`, filter, { params })
      .pipe(map((res) => ({ ...toElyPage(res.data, size), totalAmount: res.data?.totalAmount ?? 0 })));
  }

  soldArticlesPdf(filter: { startDate?: string; endDate?: string; commercial?: string }): Observable<Blob> {
    return this.http.post(`${this.root}/api/v1/credits/articles-vendus/export`, filter, { responseType: 'blob' });
  }

  transferSummary(filter: TransferFilter): Observable<TransferSummary> {
    return this.http
      .get<ApiEnvelope<TransferSummary>>(`${this.root}/api/v1/credits/collector-transfers/summary`, { params: transferParams(filter) })
      .pipe(map((res) => res.data));
  }

  transfers(filter: TransferFilter, page: number, size: number): Observable<ElyPage<TransferRow>> {
    const params = transferParams(filter).set('page', page).set('size', size);
    return this.http
      .get<ApiEnvelope<SpringPage<TransferRow>>>(`${this.root}/api/v1/credits/collector-transfers`, { params })
      .pipe(map((res) => toElyPage(res.data, size)));
  }

  formerPortfolio(kind: FormerKind, page: number, size: number, commercial?: string): Observable<ElyPage<FormerRow>> {
    let params = new HttpParams().set('page', page).set('size', size);
    if (commercial && kind === 'tontine') {
      params = params.set('commercial', commercial);
    }
    const path = kind === 'tontine' ? 'tontine/members' : kind;
    return this.http
      .get<ApiEnvelope<SpringPage<Record<string, unknown>>>>(`${this.root}/api/v1/former-portfolio/${path}`, { params })
      .pipe(map((res) => {
        const page = toElyPage(res.data, size);
        return { content: page.content.map((row) => toFormerRow(kind, row)), page: page.page };
      }));
  }

  formerDetail(kind: FormerKind, id: number): Observable<FormerDetailLine[]> {
    const path = kind === 'tontine' ? `tontine/members/${id}` : `${kind}/${id}`;
    return this.http
      .get<ApiEnvelope<Record<string, unknown>>>(`${this.root}/api/v1/former-portfolio/${path}`)
      .pipe(map((res) => toFormerLines(kind, res.data ?? {})));
  }

  cancellationPreview(filter: CancellationFilter): Observable<CancellationPreview> {
    return this.http.post<CancellationPreview>(`${this.root}/api/v1/sales/cancellation/preview`, filter);
  }

  executeCancellation(filter: CancellationFilter, reason: string, creditIds: number[]): Observable<CancellationRun> {
    return this.http.post<CancellationRun>(`${this.root}/api/v1/sales/cancellation/execute`, {
      ...filter,
      cancellationReason: reason,
      eligibleCreditIds: creditIds,
    });
  }

  cancellationRuns(page: number, size: number): Observable<ElyPage<CancellationRun>> {
    const params = new HttpParams().set('page', page).set('size', size);
    return this.http
      .get<SpringPage<CancellationRun>>(`${this.root}/api/v1/sales/cancellation/runs`, { params })
      .pipe(map((res) => toElyPage(res, size)));
  }

  cancellationRun(id: number): Observable<CancellationRun> {
    return this.http.get<CancellationRun>(`${this.root}/api/v1/sales/cancellation/runs/${id}`);
  }

  cancellationFile(fileId: number): Observable<Blob> {
    return this.http.get(`${this.root}/api/v1/sales/cancellation/files/${fileId}/download`, { responseType: 'blob' });
  }

  orders(statuses: string[], page: number, size: number, search?: string, source?: string): Observable<ElyPage<OrderRow>> {
    let params = new HttpParams().set('page', page).set('size', size).set('sort', 'orderDate,desc');
    statuses.forEach((status) => (params = params.append('statuses', status)));
    if (search) {
      params = params.set('search', search);
    }
    if (source) {
      params = params.set('source', source);
    }
    return this.http
      .get<ApiEnvelope<SpringPage<Record<string, any>>>>(`${this.root}/api/v1/orders`, { params })
      .pipe(map((res) => {
        const page = toElyPage(res.data, size);
        return { content: page.content.map(toOrderRow), page: page.page };
      }));
  }

  orderPdf(orderId: number): Observable<Blob> {
    return this.http.get(`${this.root}/api/v1/orders/${orderId}/pdf`, { responseType: 'blob' });
  }

  setOrderStatus(orderIds: number[], newStatus: string): Observable<unknown> {
    return this.http.patch(`${this.root}/api/v1/orders/status`, { orderIds, newStatus });
  }

  deliverOrder(orderId: number): Observable<unknown> {
    return this.http.post(`${this.root}/api/v1/orders/${orderId}/sell`, {});
  }

  requestStockForOrders(orderIds: number[]): Observable<unknown> {
    return this.http.post(`${this.root}/api/stock-requests/from-orders`, { orderIds, forNextMonth: false });
  }

  createOrder(clientId: number, items: { articleId: number; quantity: number }[]): Observable<unknown> {
    return this.http.post(`${this.root}/api/v1/orders`, { clientId, items });
  }

  searchArticles(keyword: string): Observable<ArticleOption[]> {
    const params = new HttpParams().set('page', 0).set('size', 10);
    return this.http
      .post<ApiEnvelope<SpringPage<Record<string, any>>>>(
        `${this.root}/api/v1/articles/elasticsearch/enabled`, { keyword }, { params })
      .pipe(map((res) => (res.data?.content ?? []).map((row) => ({
        id: row['id'],
        name: row['commercialName'] || row['name'],
        creditSalePrice: row['creditSalePrice'],
      }))));
  }
}

export interface TransferFilter {
  oldCollector?: string;
  newCollector?: string;
  fromDate?: string;
  toDate?: string;
}

function transferParams(filter: TransferFilter): HttpParams {
  let params = new HttpParams();
  for (const [key, value] of Object.entries(filter)) {
    if (value) {
      params = params.set(key, value);
    }
  }
  return params;
}

function fullName(row: Record<string, unknown>): string {
  return `${row['firstname'] ?? ''} ${row['lastname'] ?? ''}`.trim() || String(row['clientCode'] ?? '—');
}

function toFormerRow(kind: FormerKind, row: Record<string, unknown>): FormerRow {
  if (kind === 'tontine') {
    return {
      id: Number(row['memberId']),
      reference: String(row['clientCode'] ?? ''),
      name: fullName(row),
      phone: row['phone'] as string,
      amount: Number(row['ownCollectionsTotal'] ?? 0),
      secondary: Number(row['ownCollectionsCount'] ?? 0),
      date: null,
    };
  }
  if (kind === 'credits') {
    return {
      id: Number(row['creditId']),
      reference: row['reference'] as string,
      name: fullName(row),
      phone: row['phone'] as string,
      amount: Number(row['totalRemainingAtHandover'] ?? 0),
      secondary: Number(row['ownRecoveriesTotal'] ?? 0),
      date: (row['handoverDate'] as string) ?? (row['beginDate'] as string),
    };
  }
  return {
    id: Number(row['clientId']),
    reference: String(row['clientCode'] ?? ''),
    name: fullName(row),
    phone: row['phone'] as string,
    amount: Number(row['ownSalesTotal'] ?? 0),
    date: null,
  };
}

function toFormerLines(kind: FormerKind, data: Record<string, unknown>): FormerDetailLine[] {
  const rows = (kind === 'tontine' ? data['collections'] : kind === 'credits' ? data['timelines'] : data['sales']) as
    Record<string, unknown>[] | undefined;
  return (rows ?? []).map((row) => ({
    id: Number(row['id'] ?? row['creditId']),
    date: String(row['collectionDate'] ?? row['operationDate'] ?? row['saleDate'] ?? ''),
    amount: Number(row['amount'] ?? row['totalAmount'] ?? 0),
    reference: row['reference'] as string,
  }));
}

function toOrderRow(row: Record<string, any>): OrderRow {
  const client = row['client'] ?? {};
  return {
    id: row['id'],
    orderDate: row['orderDate'],
    status: row['status'],
    totalAmount: row['totalAmount'] ?? 0,
    clientName: client.fullName || `${client.firstname ?? ''} ${client.lastname ?? ''}`.trim(),
    commercial: client.collector ?? row['commercial'] ?? null,
    items: (row['items'] ?? []).map((item: any) => ({
      name: item.article?.commercialName || item.article?.name || 'Article',
      quantity: item.quantity,
    })),
    hasStockRequest: !!row['activeStockRequest'],
  };
}
