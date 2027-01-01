import { Injectable, Optional } from '@angular/core';
import { HttpClient, HttpParams } from '@angular/common/http';
import { Observable, from } from 'rxjs';
import { map, switchMap, tap } from 'rxjs/operators';
import { environment } from '../../../../environments/environment';
import { AuthService } from '../../../core/services/auth.service';
import { DatabaseService } from '../../../core/services/database.service';
import { MobileActivityJournalService } from '../../../core/telemetry/mobile-activity-journal.service';
import {
  StockRequest,
  StockRequestItemPayload,
  StockRequestCreateDto,
  CreateStockRequestPayload
} from '../models/stock-request.model';
import {
  StockReturn,
  StockReturnCreateBody,
  CreateStockReturnPayload,
  StockReturnItemPayload
} from '../models/stock-return.model';
import { CreateTontineRequestPayload, StockTontineRequest } from '../models/stock-tontine-request.model';
import { CreateTontineReturnPayload, StockTontineReturn } from '../models/stock-tontine-return.model';
import { StockPage } from '../models/stock-page.model';

@Injectable({
  providedIn: 'root'
})
export class StockApiService {
  private readonly baseUrl = environment.apiUrl;
  private readonly defaultListSize = 100;

  constructor(
    private http: HttpClient,
    private authService: AuthService,
    private database: DatabaseService,
    @Optional() private activityJournal?: MobileActivityJournalService
  ) {}

  getStandardRequests(page = 0, size = this.defaultListSize): Observable<StockPage<StockRequest>> {
    return this.http.get<any>(`${this.baseUrl}/api/v2/commercial-stock-requests`, {
      params: this.pageParams(page, size).set('activityType', 'CREDIT')
    }).pipe(map(body => this.unwrapPage<StockRequest>(body)));
  }

  getTontineRequests(page = 0, size = this.defaultListSize): Observable<StockPage<StockTontineRequest>> {
    return this.http.get<any>(`${this.baseUrl}/api/v2/commercial-stock-requests`, {
      params: this.pageParams(page, size).set('activityType', 'TONTINE')
    }).pipe(map(body => this.unwrapPage<StockTontineRequest>(body)));
  }

  getStandardReturns(page = 0, size = this.defaultListSize): Observable<StockPage<StockReturn>> {
    return this.http.get<any>(`${this.baseUrl}/api/v2/commercial-stock-requests/returns`, {
      params: this.pageParams(page, size).set('activityType', 'CREDIT')
    }).pipe(map(body => this.unwrapPage<StockReturn>(body)));
  }

  getTontineReturns(page = 0, size = this.defaultListSize): Observable<StockPage<StockTontineReturn>> {
    return this.http.get<any>(`${this.baseUrl}/api/v2/commercial-stock-requests/returns`, {
      params: this.pageParams(page, size).set('activityType', 'TONTINE')
    }).pipe(map(body => this.unwrapPage<StockTontineReturn>(body)));
  }

  /**
   * POST /api/stock-requests/create
   * Backend : StockRequestCreateDto { request, forNextMonth }
   */
  createStandardRequest(
    payload: CreateStockRequestPayload | StockRequestItemPayload[],
    forNextMonth = false
  ): Observable<StockRequest> {
    const items = Array.isArray(payload) ? payload : payload.items;
    const nextMonth = Array.isArray(payload) ? forNextMonth : (payload.forNextMonth ?? forNextMonth);
    const body: StockRequestCreateDto = {
      request: {
        collector: this.currentCollector(),
        items
      },
      forNextMonth: nextMonth
    };
    return this.postWithArticles(`${this.baseUrl}/api/v2/commercial-stock-requests`, {
      commercialUsername: this.currentCollector(),
      activityType: 'CREDIT'
    }, items.map(item => ({ ref: (item as any).articleId ?? (item as any).article?.id, quantity: item.quantity }))).pipe(
      tap((created: any) => {
        this.activityJournal?.track('STOCK_REQUEST_CREATED', 'BUSINESS', {
          entityType: 'STOCK_REQUEST',
          entityUid: created?.id != null ? String(created.id) : null,
          offline: false,
          activityType: 'CREDIT',
          lineCount: items.length,
        });
      })
    );
  }

  /**
   * POST /api/stock-returns/create
   * Backend : entité StockReturn (items + collector + note)
   */
  createStandardReturn(payload: CreateStockReturnPayload | StockReturnItemPayload[], note?: string): Observable<StockReturn> {
    const items = Array.isArray(payload) ? payload : payload.items;
    const noteValue = Array.isArray(payload) ? note : (payload.comment?.trim() || note);
    const body: StockReturnCreateBody = {
      collector: this.currentCollector(),
      items,
      note: noteValue?.trim() || undefined
    };
    return this.postWithArticles(`${this.baseUrl}/api/v2/commercial-stock-requests/returns`, {
      commercialUsername: this.currentCollector(),
      activityType: 'CREDIT',
      note: noteValue?.trim() || undefined
    }, items.map(item => ({ ref: (item as any).articleId ?? (item as any).article?.id, quantity: item.quantity }))).pipe(
      tap((created: any) => {
        this.activityJournal?.track('STOCK_RETURN_CREATED', 'BUSINESS', {
          entityType: 'STOCK_RETURN',
          entityUid: created?.id != null ? String(created.id) : null,
          offline: false,
          activityType: 'CREDIT',
          lineCount: items.length,
        });
      })
    );
  }

  createTontineRequest(payload: CreateTontineRequestPayload): Observable<StockTontineRequest> {
    return this.postWithArticles(`${this.baseUrl}/api/v2/commercial-stock-requests`, {
      commercialUsername: payload.collector ?? this.currentCollector(),
      activityType: 'TONTINE',
      // Sans la clé, un renvoi après une coupure réseau créait une seconde demande.
      clientRequestId: payload.clientRequestId
    }, payload.items.map(item => ({ ref: item.article.id, quantity: item.quantity }))).pipe(
      tap((created: any) => {
        this.activityJournal?.track('STOCK_REQUEST_CREATED', 'BUSINESS', {
          entityType: 'STOCK_REQUEST',
          entityUid: created?.id != null ? String(created.id) : (payload.clientRequestId ?? null),
          offline: false,
          activityType: 'TONTINE',
          lineCount: payload.items.length,
        });
      })
    );
  }

  createTontineReturn(payload: CreateTontineReturnPayload): Observable<StockTontineReturn> {
    return this.postWithArticles(`${this.baseUrl}/api/v2/commercial-stock-requests/returns`, {
      commercialUsername: payload.collector ?? this.currentCollector(),
      activityType: 'TONTINE',
      note: payload.comment?.trim() || undefined
    }, payload.items.map(item => ({ ref: item.article.id, quantity: item.quantity }))).pipe(
      tap((created: any) => {
        this.activityJournal?.track('STOCK_RETURN_CREATED', 'BUSINESS', {
          entityType: 'STOCK_RETURN',
          entityUid: created?.id != null ? String(created.id) : null,
          offline: false,
          activityType: 'TONTINE',
          lineCount: payload.items.length,
        });
      })
    );
  }

  /**
   * L'API désigne les articles par leur identifiant serveur ; le téléphone par leur `sync_uid`.
   * Un article introuvable arrête l'envoi : deviner un nombre désignerait un autre article.
   */
  private postWithArticles(
    url: string,
    body: Record<string, unknown>,
    lines: Array<{ ref: string | number; quantity: number }>
  ): Observable<any> {
    const send = (items: Array<{ articleId: number; quantity: number }>) =>
      this.http.post<any>(url, { ...body, items }).pipe(map(response => response?.data ?? response));
    if (lines.every(line => /^\d+$/.test(String(line.ref)))) {
      return send(lines.map(line => ({ articleId: Number(line.ref), quantity: line.quantity })));
    }
    return from(Promise.all(lines.map(async line => ({
      articleId: await this.serverArticleId(String(line.ref)),
      quantity: line.quantity
    })))).pipe(switchMap(send));
  }

  private async serverArticleId(ref: string): Promise<number> {
    if (/^\d+$/.test(ref)) {
      return Number(ref);
    }
    const row = (await this.database.query('SELECT serverId FROM articles WHERE id = ?', [ref])).values?.[0];
    if (!row?.serverId) {
      throw new Error('Article non synchronisé : synchronisez avant de l\'ajouter à une demande.');
    }
    return Number(row.serverId);
  }

  cancelStandardRequest(id: number): Observable<void> {
    return this.http.post<void>(`${this.baseUrl}/api/v2/commercial-stock-requests/${id}/cancel`, {}).pipe(
      tap(() => {
        this.activityJournal?.track('STOCK_REQUEST_CANCELLED', 'BUSINESS', {
          entityType: 'STOCK_REQUEST',
          entityUid: String(id),
          offline: false,
          activityType: 'CREDIT',
        });
      })
    );
  }

  getStandardRequestById(id: number): Observable<StockRequest> {
    return this.http.get<any>(`${this.baseUrl}/api/v2/commercial-stock-requests/${id}`)
      .pipe(map(body => body?.data ?? body));
  }

  getStandardReturnById(id: number): Observable<StockReturn> {
    return this.http.get<any>(`${this.baseUrl}/api/v2/commercial-stock-requests/returns/${id}`)
      .pipe(map(body => body?.data ?? body));
  }

  getTontineRequestById(id: number): Observable<StockTontineRequest> {
    return this.http.get<any>(`${this.baseUrl}/api/v2/commercial-stock-requests/${id}`)
      .pipe(map(body => body?.data ?? body));
  }

  getTontineReturnById(id: number): Observable<StockTontineReturn> {
    return this.http.get<any>(`${this.baseUrl}/api/v2/commercial-stock-requests/returns/${id}`)
      .pipe(map(body => body?.data ?? body));
  }

  cancelStandardReturn(id: number): Observable<void> {
    return this.http.post<void>(`${this.baseUrl}/api/v2/commercial-stock-requests/returns/${id}/cancel`, {}).pipe(
      tap(() => {
        this.activityJournal?.track('STOCK_RETURN_CANCELLED', 'BUSINESS', {
          entityType: 'STOCK_RETURN',
          entityUid: String(id),
          offline: false,
          activityType: 'CREDIT',
        });
      })
    );
  }

  cancelTontineRequest(id: number): Observable<void> {
    return this.http.post<void>(`${this.baseUrl}/api/v2/commercial-stock-requests/${id}/cancel`, {}).pipe(
      tap(() => {
        this.activityJournal?.track('STOCK_REQUEST_CANCELLED', 'BUSINESS', {
          entityType: 'STOCK_REQUEST',
          entityUid: String(id),
          offline: false,
          activityType: 'TONTINE',
        });
      })
    );
  }

  cancelTontineReturn(id: number): Observable<void> {
    return this.http.post<void>(`${this.baseUrl}/api/v2/commercial-stock-requests/returns/${id}/cancel`, {}).pipe(
      tap(() => {
        this.activityJournal?.track('STOCK_RETURN_CANCELLED', 'BUSINESS', {
          entityType: 'STOCK_RETURN',
          entityUid: String(id),
          offline: false,
          activityType: 'TONTINE',
        });
      })
    );
  }

  private unwrapPage<T>(body: any): StockPage<T> {
    const page = body?.data ?? body;
    return page as StockPage<T>;
  }

  private pageParams(page: number, size: number): HttpParams {
    return new HttpParams()
      .set('page', String(page))
      .set('size', String(size));
  }

  private currentCollector(): string | undefined {
    return this.authService.currentUser?.username;
  }
}
