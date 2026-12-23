import { HttpClient } from '@angular/common/http';
import { Injectable } from '@angular/core';
import { Observable } from 'rxjs';
import { map } from 'rxjs/operators';
import { environment } from '@env/environment';

export interface OverdueCreditView {
  creditId: number;
  reference: string;
  expectedEndDate: string;
  totalAmountRemaining: number;
}

export interface OverdueCreditSettlementPreview {
  memberId: number;
  availableContribution: number;
  totalOverdueRemaining: number;
  amountToSettle: number;
  remainingForDelivery: number;
  canDeliverGoods: boolean;
  overdueCredits: OverdueCreditView[];
}

@Injectable({ providedIn: 'root' })
export class TontineOverdueCreditService {
  private readonly baseUrl = `${environment.apiUrl}/v1/tontines/members`;

  constructor(private readonly http: HttpClient) {}

  preview(memberId: number): Observable<OverdueCreditSettlementPreview> {
    return this.http
      .get<any>(`${this.baseUrl}/${memberId}/overdue-credit-preview`)
      .pipe(map((res) => res?.data));
  }
}
