import { Injectable, inject } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { firstValueFrom } from 'rxjs';
import { environment } from '../../../environments/environment';
import {
  CustomerAuthDiscovery,
  CustomerLoginResponse,
} from '../../shared/models/customer-auth.model';
import { CustomerSessionService } from '../../shared/services/customer-session.service';

const DEFAULT_CUSTOMER_DISCOVERY: CustomerAuthDiscovery = {
  mode: 'JWT',
  provider: null,
  legacyPasswordLoginEnabled: true,
  oauth2Enabled: false,
  customerOAuth2Policy: 'EMBEDDED_TOKEN_EXCHANGE',
  oauth2: null,
};

@Injectable({ providedIn: 'root' })
export class CustomerAuthConfigService {
  private readonly http = inject(HttpClient);
  private readonly session = inject(CustomerSessionService);

  private discovery: CustomerAuthDiscovery = DEFAULT_CUSTOMER_DISCOVERY;
  private refreshInFlight: Promise<boolean> | null = null;

  async loadDiscovery(): Promise<CustomerAuthDiscovery> {
    try {
      const baseApi = environment.apiUrl.replace(/\/api\/customer\/?$/, '');
      const remote = await firstValueFrom(
        this.http.get<CustomerAuthDiscovery>(`${baseApi}/api/auth/config`, {
          params: { channel: 'customer' },
        }),
      );
      if (remote?.mode) {
        this.discovery = remote;
      }
    } catch {
      this.discovery = DEFAULT_CUSTOMER_DISCOVERY;
    }
    return this.discovery;
  }

  getDiscoverySnapshot(): CustomerAuthDiscovery {
    return this.discovery;
  }

  /**
   * Renouvelle silencieusement la session client via POST /api/customer/auth/refresh
   * (compatible JWT legacy et tokens RS256 OAuth2 EMBEDDED).
   */
  refreshSession(): Promise<boolean> {
    const current = this.session.currentSession;
    if (!current?.refreshToken) {
      return Promise.resolve(false);
    }
    this.refreshInFlight ??= this.doRefresh(current.refreshToken).finally(() => {
      this.refreshInFlight = null;
    });
    return this.refreshInFlight;
  }

  private async doRefresh(refreshToken: string): Promise<boolean> {
    try {
      const response = await firstValueFrom(
        this.http.post<CustomerLoginResponse>(`${environment.apiUrl}/auth/refresh`, {
          refreshToken,
        }),
      );
      if (!response?.token) {
        return false;
      }
      this.session.saveSession({
        ...response,
        refreshToken: response.refreshToken ?? refreshToken,
        isAuthenticated: true,
      });
      return true;
    } catch {
      return false;
    }
  }
}
