import { Injectable } from '@angular/core';
import { HttpClient, HttpHeaders } from '@angular/common/http';
import { Observable, of, throwError } from 'rxjs';
import { map, catchError } from 'rxjs/operators';
import { environment } from '../../../environments/environment';
import { AuthService } from './auth.service';
import { ApiResponse, CashDeskStatusResponse } from '../../models/api-sync-response.model';

@Injectable({
  providedIn: 'root'
})
export class CashDeskService {
  private baseUrl = environment.apiUrl;

  constructor(
    private http: HttpClient,
    private authService: AuthService
  ) { }

  /**
   * La synchronisation n'ouvre plus de caisse. Conservé pour les appels existants.
   * @deprecated
   */
  async checkAndOpenCashDesk(): Promise<void> {
    return;
  }

  /**
   * La caisse du téléphone n'est plus une caisse à ouvrir.
   */
  checkCashDeskStatus(): Observable<boolean> {
    return this.http.get<{ writable?: boolean }>(`${this.baseUrl}/api/v2/finance/day-status`).pipe(
      map((body) => body?.writable !== false),
      catchError(() => of(true))
    );
  }

  /**
   * Ouvre la caisse
   */
  openCashDesk(): Observable<CashDeskStatusResponse> {
    return of({ isOpened: true } as CashDeskStatusResponse);
  }

  private getAuthHeaders(): HttpHeaders {
    const user = this.authService.currentUser;
    const token = user?.accessToken;
    return new HttpHeaders({
      'Content-Type': 'application/json',
      'Authorization': `Bearer ${token}`
    });
  }

  private handleError = (error: any): Observable<never> => {
    console.error('Erreur API (CashDesk):', error);
    return throwError(error);
  };
}
