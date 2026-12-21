import { DOCUMENT } from '@angular/common';
import { HttpClient, HttpErrorResponse, HttpHeaders } from '@angular/common/http';
import { Injectable, computed, inject, signal } from '@angular/core';
import { firstValueFrom } from 'rxjs';
import { environment } from 'src/environments/environment';

export interface MobileCompanyBranding {
  companyName: string;
  shortName: string | null;
  tagline: string | null;
  address: string | null;
  phone: string | null;
  email: string | null;
  website: string | null;
  primaryColor: string;
  secondaryColor: string;
  accentColor: string;
  hasLogo: boolean;
  logoUrl: string | null;
  themeVersion: number;
}

interface CachedMobileBranding {
  data: MobileCompanyBranding;
  etag: string | null;
}

export const MOBILE_BRANDING_CACHE_KEY = 'elykia_mobile_company_branding_v1';

export const DEFAULT_MOBILE_COMPANY_BRANDING: MobileCompanyBranding = {
  companyName: 'AMENOUVEVE-YAVEH',
  shortName: 'Amenouveve-yaveh',
  tagline: 'L’outil du commercial, au rythme du terrain',
  address: null,
  phone: null,
  email: null,
  website: null,
  primaryColor: '#003366',
  secondaryColor: '#0095c8',
  accentColor: '#00c2a8',
  hasLogo: false,
  logoUrl: null,
  themeVersion: 1,
};

@Injectable({
  providedIn: 'root',
})
export class CompanyBrandingService {
  private readonly http = inject(HttpClient, { optional: true });
  private readonly document = inject(DOCUMENT);

  private readonly brandingEndpoint = `${environment.apiUrl.replace(/\/+$/, '')}/api/public/company/branding`;
  private readonly state = signal<MobileCompanyBranding>(DEFAULT_MOBILE_COMPANY_BRANDING);
  private cachedEtag: string | null = null;

  readonly branding = this.state.asReadonly();

  readonly displayName = computed<string>(() => {
    const name = this.state().companyName?.trim();
    return name || DEFAULT_MOBILE_COMPANY_BRANDING.companyName;
  });

  readonly shortName = computed<string>(() => {
    const short = this.state().shortName?.trim();
    return short || this.displayName();
  });

  readonly tagline = computed<string>(() => {
    const tagline = this.state().tagline?.trim();
    return tagline || DEFAULT_MOBILE_COMPANY_BRANDING.tagline || '';
  });

  readonly customLogoUrl = computed<string | null>(() => {
    const current = this.state();
    if (!current.hasLogo || !current.logoUrl) {
      return null;
    }
    if (/^https?:\/\//i.test(current.logoUrl)) {
      return current.logoUrl;
    }
    const base = environment.apiUrl.replace(/\/+$/, '');
    return `${base}${current.logoUrl.startsWith('/') ? '' : '/'}${current.logoUrl}`;
  });

  constructor() {
    this.hydrateFromCache();
    this.applyToDocument();
  }

  async init(): Promise<void> {
    if (!this.http) {
      return;
    }
    try {
      let headers = new HttpHeaders();
      if (this.cachedEtag) {
        headers = headers.set('If-None-Match', this.cachedEtag);
      }
      const response = await firstValueFrom(
        this.http.get<MobileCompanyBranding>(this.brandingEndpoint, {
          headers,
          observe: 'response',
        }),
      );
      if (response.body) {
        const etag = response.headers.get('ETag') ?? `"company-v${response.body.themeVersion}"`;
        this.commit(response.body, etag);
      }
    } catch (error) {
      if (error instanceof HttpErrorResponse && error.status === 304) {
        return;
      }
    }
  }

  private commit(profile: MobileCompanyBranding, etag: string | null): void {
    const merged: MobileCompanyBranding = {
      ...DEFAULT_MOBILE_COMPANY_BRANDING,
      ...profile,
    };
    this.cachedEtag = etag;
    this.state.set(merged);
    this.persistToCache(merged, etag);
    this.applyToDocument();
  }

  private hydrateFromCache(): void {
    try {
      const raw = localStorage.getItem(MOBILE_BRANDING_CACHE_KEY);
      if (!raw) {
        return;
      }
      const cached = JSON.parse(raw) as CachedMobileBranding;
      if (cached?.data?.companyName) {
        this.state.set({ ...DEFAULT_MOBILE_COMPANY_BRANDING, ...cached.data });
        this.cachedEtag = cached.etag ?? null;
      }
    } catch {
      // Keep defaults when the cache is unreadable.
    }
  }

  private persistToCache(data: MobileCompanyBranding, etag: string | null): void {
    try {
      localStorage.setItem(MOBILE_BRANDING_CACHE_KEY, JSON.stringify({ data, etag }));
    } catch {
      // Ignore quota errors; branding still lives in memory.
    }
  }

  private applyToDocument(): void {
    if (this.document) {
      this.document.title = this.shortName();
    }
  }
}
