import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable, map, of, shareReplay } from 'rxjs';
import { environment } from '@env/environment';
import { TokenStorageService } from '@shared/service/token-storage.service';

interface ApiResponse<T> {
  data: T;
}

interface AgencyChoice {
  id: number;
  code?: string | null;
}

/**
 * Agence à joindre aux lectures stock d'un profil global.
 * Le profil terrain est déjà cloisonné côté serveur ; le gestionnaire et l'admin
 * n'ont souvent pas d'agence, et l'API refuse alors la liste dès qu'une seconde agence existe.
 */
@Injectable({ providedIn: 'root' })
export class StockAgencyScopeService {
  private readonly http = inject(HttpClient);
  private readonly tokens = inject(TokenStorageService);
  private fallback$?: Observable<number | null>;

  clearCache(): void {
    this.fallback$ = undefined;
  }

  currentAgencyId(): Observable<number | null> {
    const stored = this.tokens.getAgencyId();
    if (stored) {
      const parsed = Number(stored);
      if (Number.isFinite(parsed) && parsed > 0) {
        return of(parsed);
      }
    }
    const userAgency = this.tokens.getUser()?.agencyId;
    if (userAgency != null && userAgency !== '') {
      const parsed = Number(userAgency);
      if (Number.isFinite(parsed) && parsed > 0) {
        return of(parsed);
      }
    }
    this.fallback$ ??= this.http
      .get<ApiResponse<AgencyChoice[]>>(`${environment.apiUrl}/api/v2/stock/agencies`)
      .pipe(
        map((response) => {
          const agencies = response?.data ?? [];
          const chosen = agencies.find((agency) => agency.code === 'DEFAULT') ?? agencies[0];
          return chosen?.id ?? null;
        }),
        shareReplay(1),
      );
    return this.fallback$;
  }
}
