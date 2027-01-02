import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable, map } from 'rxjs';
import { environment } from '@env/environment';
import { ElyPage } from '@shared/models/ely-page.model';

export interface CreditToCollect {
  creditId: number;
  reference: string;
  clientId: number;
  clientName: string;
  quarter: string | null;
  dailyStake: number;
  remaining: number;
  reliquat: number;
}

export interface CollectionUnit {
  creditId: number;
  clientId: number;
  amount: number;
  recoveryId: string;
}

export interface CollectionResult {
  successRecoveryIds: string[];
  failedRecoveries: { recoveryId: string; errorMessage: string }[];
}

/** Saisie des encaissements d'une tournée (ancienne « TFJ »). */
@Injectable({ providedIn: 'root' })
export class CollectionEntryService {
  private readonly http = inject(HttpClient);
  private readonly root = environment.apiUrl;

  toCollect(collector: string, search: string, page: number, size: number): Observable<ElyPage<CreditToCollect>> {
    let params = new HttpParams().set('collector', collector).set('page', page).set('size', size);
    if (search) {
      params = params.set('search', search);
    }
    return this.http
      .get<{ data: ElyPage<CreditToCollect> }>(`${this.root}/api/v1/credits/to-collect`, { params })
      .pipe(map((res) => res.data));
  }

  send(collector: string, recoveries: CollectionUnit[]): Observable<CollectionResult> {
    return this.http
      .post<{ data: CollectionResult }>(`${this.root}/api/v1/credits/recoveries/batch`, {
        collector,
        source: 'WEB_TFJ_BATCH',
        recoveries,
      })
      .pipe(map((res) => res.data));
  }
}
