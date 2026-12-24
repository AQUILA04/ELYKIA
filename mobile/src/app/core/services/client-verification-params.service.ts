import { HttpClient } from '@angular/common/http';
import { Injectable } from '@angular/core';
import { firstValueFrom } from 'rxjs';
import { environment } from 'src/environments/environment';

const CACHE_KEY = 'elykia_client_verification_params_v1';
const CACHE_TTL_MS = 6 * 60 * 60 * 1000;

export interface ClientVerificationParams {
  verificationRequired: boolean;
  orderAllowedBeforeVerification: boolean;
  updatedAt: number;
}

@Injectable({ providedIn: 'root' })
export class ClientVerificationParamsService {
  private readonly apiUrl = `${environment.apiUrl}/api/parameters/enabled`;
  private cached: ClientVerificationParams = this.loadFromStorage();

  constructor(private readonly http: HttpClient) {}

  get verificationRequired(): boolean {
    return this.cached.verificationRequired;
  }

  get orderAllowedBeforeVerification(): boolean {
    return this.cached.orderAllowedBeforeVerification;
  }

  canCreateOrderOffline(secretaryVerificationStatus?: string | null): boolean {
    if (!this.cached.verificationRequired) {
      return true;
    }
    if (this.cached.orderAllowedBeforeVerification) {
      return true;
    }
    return secretaryVerificationStatus !== 'PENDING' && secretaryVerificationStatus !== 'REJECTED';
  }

  canDeliverOrSellOffline(secretaryVerificationStatus?: string | null): boolean {
    if (!this.cached.verificationRequired) {
      return true;
    }
    return secretaryVerificationStatus !== 'PENDING' && secretaryVerificationStatus !== 'REJECTED';
  }

  async refresh(force = false): Promise<ClientVerificationParams> {
    if (!force && Date.now() - this.cached.updatedAt < CACHE_TTL_MS) {
      return this.cached;
    }
    try {
      const [reqRes, orderRes] = await Promise.all([
        firstValueFrom(this.http.get<any>(`${this.apiUrl}/CLIENT_SECRETARY_VERIFICATION_REQUIRED`)),
        firstValueFrom(this.http.get<any>(`${this.apiUrl}/CLIENT_ORDER_ALLOWED_BEFORE_VERIFICATION`)),
      ]);
      this.cached = {
        verificationRequired: this.readEnabledFlag(reqRes, false),
        orderAllowedBeforeVerification: this.readEnabledFlag(orderRes, true),
        updatedAt: Date.now(),
      };
      this.saveToStorage(this.cached);
    } catch {
      // Hors ligne : conserver le dernier cache local.
    }
    return this.cached;
  }

  /** `/api/parameters/enabled/{key}` renvoie un booléen brut. Un objet mock ou une enveloppe n'active rien. */
  private readEnabledFlag(response: unknown, fallback: boolean): boolean {
    if (response === true || response === false) {
      return response;
    }
    if (response && typeof response === 'object' && 'data' in response) {
      const data = (response as { data: unknown }).data;
      if (data === true || data === false) {
        return data;
      }
    }
    return fallback;
  }

  private loadFromStorage(): ClientVerificationParams {
    try {
      const raw = localStorage.getItem(CACHE_KEY);
      if (raw) {
        const parsed = JSON.parse(raw);
        return {
          verificationRequired: Boolean(parsed.verificationRequired),
          orderAllowedBeforeVerification: parsed.orderAllowedBeforeVerification !== false,
          updatedAt: Number(parsed.updatedAt ?? 0),
        };
      }
    } catch {
      // ignore storage errors
    }
    return { verificationRequired: false, orderAllowedBeforeVerification: true, updatedAt: 0 };
  }

  private saveToStorage(params: ClientVerificationParams): void {
    try {
      localStorage.setItem(CACHE_KEY, JSON.stringify(params));
    } catch {
      // ignore storage errors
    }
  }
}
