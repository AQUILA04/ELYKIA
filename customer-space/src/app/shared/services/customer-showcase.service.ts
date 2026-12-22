import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable, catchError, of } from 'rxjs';
import { environment } from '../../../environments/environment';

export interface CustomerShowcasePack {
  id: number;
  name: string;
  description?: string | null;
  imageUrl?: string | null;
}

@Injectable({ providedIn: 'root' })
export class CustomerShowcaseService {
  private readonly http = inject(HttpClient);
  private readonly endpoint = `${environment.apiUrl.replace(/\/+$/, '')}/api/public/customer/showcase`;

  listPublishedPacks(): Observable<CustomerShowcasePack[]> {
    return this.http.get<CustomerShowcasePack[]>(this.endpoint).pipe(catchError(() => of([])));
  }
}
