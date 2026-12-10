import { Injectable, signal } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { firstValueFrom } from 'rxjs';
import { environment } from '@env/environment';
import {
  AuthClientDiscovery,
  DEFAULT_AUTH_DISCOVERY,
} from './auth-config.model';

@Injectable({
  providedIn: 'root',
})
export class AuthConfigService {
  private readonly configSignal = signal<AuthClientDiscovery>(DEFAULT_AUTH_DISCOVERY);
  private loaded = false;

  readonly config = this.configSignal.asReadonly();

  constructor(private readonly http: HttpClient) {}

  async init(): Promise<void> {
    if (this.loaded) {
      return;
    }
    try {
      const discovery = await firstValueFrom(
        this.http.get<AuthClientDiscovery>(`${environment.apiUrl}/api/auth/config`, {
          params: { channel: 'web' },
        }),
      );
      if (discovery && discovery.mode) {
        this.configSignal.set(discovery);
      }
    } catch {
      // Fallback silencieux sur le mode JWT historique si le backend n'expose pas encore /config
      this.configSignal.set(DEFAULT_AUTH_DISCOVERY);
    } finally {
      this.loaded = true;
    }
  }

  getSnapshot(): AuthClientDiscovery {
    return this.configSignal();
  }

  isOAuth2Enabled(): boolean {
    const cfg = this.configSignal();
    return cfg.oauth2Enabled && !!cfg.oauth2?.authorizationEndpoint && !!cfg.oauth2?.tokenEndpoint;
  }

  isLegacyPasswordEnabled(): boolean {
    return this.configSignal().legacyPasswordLoginEnabled;
  }
}
