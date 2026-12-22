import { HttpClient } from '@angular/common/http';
import { Injectable, inject, signal } from '@angular/core';
import { firstValueFrom } from 'rxjs';

export interface CompanyPackSlide {
  title: string;
  text: string;
  image: string | null;
}

export interface CompanyPackCard {
  title: string;
  subtitle: string;
  image: string | null;
}

export interface CompanyPackManifest {
  slug: string | null;
  supportHours: string | null;
  heroSlides: CompanyPackSlide[];
  marketingCards: CompanyPackCard[];
}

const EMPTY_MANIFEST: CompanyPackManifest = {
  slug: null,
  supportHours: null,
  heroSlides: [],
  marketingCards: [],
};

@Injectable({ providedIn: 'root' })
export class CustomerCompanyPackService {
  private readonly http = inject(HttpClient, { optional: true });
  private readonly state = signal<CompanyPackManifest>(EMPTY_MANIFEST);

  readonly manifest = this.state.asReadonly();

  async init(): Promise<void> {
    if (!this.http) {
      return;
    }
    try {
      const manifest = await firstValueFrom(this.http.get<CompanyPackManifest>('assets/company-pack/manifest.json'));
      this.state.set({
        slug: manifest.slug ?? null,
        supportHours: manifest.supportHours ?? null,
        heroSlides: manifest.heroSlides ?? [],
        marketingCards: manifest.marketingCards ?? [],
      });
    } catch {
      this.state.set(EMPTY_MANIFEST);
    }
  }
}
