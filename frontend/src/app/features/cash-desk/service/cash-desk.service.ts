import { Injectable } from '@angular/core';
import { HttpClient, HttpHeaders } from '@angular/common/http';
import { Observable, throwError } from 'rxjs';
import { catchError, map } from 'rxjs/operators';
import { environment } from '@env/environment';
import { DefaultDailyStakeDto, SpecialDailyStakeDto, TicketingDto, UnifiedRecoveryBatchDto } from '../default-daily-stake-dto';
import { TokenStorageService } from '@shared/service/token-storage.service';


@Injectable({
  providedIn: 'root'
})
export class CashDeskService {

  private apiUrl = `${environment.apiUrl}/api/v1/cash-desks`;
  private baseUrl = `${environment.apiUrl}/api/v1/credits`;
  private dailyStakeUrl = `${environment.apiUrl}/api/v1/credits`;


  constructor(private http: HttpClient,
    private tokenStorage : TokenStorageService
  ) {}

  getHeader(){
    const token = this.tokenStorage.getToken();
    const headers = new HttpHeaders({
      Authorization: `Bearer ${token}`
    });
    return headers;
  }

  checkOpenCashDesk(): Observable<any> {
    const headers= this.getHeader();
    return this.http.get<any>(`${environment.apiUrl}/api/v2/finance/day-status`, { headers }).pipe(
      map((body) => ({ statusCode: 200, data: body?.writable !== false }))
    );
  }

  openCashDesk(): Observable<any> {
    const headers= this.getHeader();
    return this.http.get(`${this.apiUrl}/open`,{headers});
  }
  closeCashDesk(): Observable<any> {
    const headers = this.getHeader();
    const today = new Date().toISOString().slice(0, 10);
    return this.http.post(`${environment.apiUrl}/api/v2/sales/day-closures/${today}/close`, { note: '' }, { headers });
  }

// submitFinalData(finalData: { normalStake: any[]; specialStake: any[]; ticketingData: any }): Observable<any> {
//   return this.http.get(`${this.apiUrl}/close`, finalData);
// }


  downloadDailyOperation(username: string | null): Observable<any> {
    const headers= this.getHeader();
    return this.http.get(`${this.apiUrl}/print-daily-operation/pdf/${username}`, { responseType: 'blob', headers },);
  }

  // getAllCreditsByCollector(): Observable<any[]> {
  //   return this.http.get<any>(`${this.baseUrl}/by-collector/all`).pipe(
  //     map(response => response.data)
  //   );
  // }
  getAllCreditsByCollector(): Observable<any[]> {
    const token = this.tokenStorage.getToken();
    const headers = new HttpHeaders({
      Authorization: `Bearer ${token}`
    });
    return this.http.get<any>(`${this.baseUrl}/by-collector/all`, { headers })
      .pipe(
        map(response => response.data),
        catchError(error => {
          console.error('Error fetching credits:', error);
          return throwError(() => new Error('Error fetching credits.'));
        })
      );
  }

  getAllCreditsByCollectorV2(): Observable<{ [key: string]: any[] }> {
    const token = this.tokenStorage.getToken();
    const headers = new HttpHeaders({
      Authorization: `Bearer ${token}`
    });
    return this.http.get<any>(`${this.baseUrl}/by-collector/all-grouped`, { headers })
      .pipe(
        map(response => response.data),
        catchError(error => {
          console.error('Error fetching credits:', error);
          return throwError(() => new Error('Error fetching credits.'));
        })
      );
  }



  submitUnifiedRecoveries(dto: UnifiedRecoveryBatchDto): Observable<any> {
    const headers = this.getHeader();
    return this.http.post<any>(`${this.dailyStakeUrl}/recoveries/batch`, dto, { headers });
  }

  submitOperations(dto: DefaultDailyStakeDto): Observable<any> {
    const headers= this.getHeader();
    return this.http.post<any>(`${this.dailyStakeUrl}/default-daily-stake`, dto, { headers });
  }

  submitSpecialDailyStake(dto: SpecialDailyStakeDto): Observable<any> {
    const headers= this.getHeader();
    return this.http.post<any>(`${this.dailyStakeUrl}/special-daily-stake`, dto, { headers });
  }

  getUsername(): string | null {
    return this.tokenStorage.getUser()?.username ?? localStorage.getItem('username');
  }
  submitTicketing(dto: TicketingDto): Observable<any> {
    return this.http.post(`${environment.apiUrl}/api/v2/finance/day-ticketing`, dto);
  }

  submitLegacyTicketing(dto: TicketingDto): Observable<any> {
    const headers= this.getHeader();
    return this.http.patch<any>(`${this.apiUrl}/ticketing`, dto, {headers});
  }
}
