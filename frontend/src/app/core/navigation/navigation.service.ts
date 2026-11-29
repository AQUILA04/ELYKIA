import { HttpClient } from '@angular/common/http';
import { computed, DestroyRef, inject, Injectable, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { NavigationEnd, Router } from '@angular/router';
import { NgxPermissionsService } from 'ngx-permissions';
import { catchError, filter, of } from 'rxjs';
import { environment } from '@env/environment';
import {
  APP_MODULES,
  AppFeatureLink,
  AppModule,
  AppModuleId,
  AppModuleSection,
  findFeatureByUrl,
  findModuleByUrl,
  normalizeUrlPath,
} from './app-modules.registry';

export interface NavigationAttentionPoint {
  id: string;
  moduleId: AppModuleId | string;
  severity: 'late' | 'warn' | 'info';
  title: string;
  detail: string;
  count?: number;
  route?: string;
  actionLabel?: string;
}

interface ApiResponse<T> {
  data?: T;
}

/** Entrée localStorage permettant de forcer la navigation v2 sur un poste (recette). */
export const NAV_V2_OVERRIDE_STORAGE_ENTRY = 'elykia-ui-navigation-override';

/** La navigation v2 reste désactivée tant que le paramètre UI_NAVIGATION_V2 n'est pas activé. */
const NAV_V2_DEFAULT = false;

@Injectable({
  providedIn: 'root',
})
export class NavigationService {
  private readonly router = inject(Router);
  private readonly http = inject(HttpClient);
  private readonly permissionsService = inject(NgxPermissionsService);
  private readonly destroyRef = inject(DestroyRef);

  private readonly currentUrlSignal = signal<string>(normalizeUrlPath(this.router.url || '/home'));
  private readonly permissionsSignal = signal<ReadonlySet<string>>(new Set());
  private readonly badgesSignal = signal<Record<string, number>>({});
  private readonly attentionSignal = signal<readonly NavigationAttentionPoint[]>([]);
  private readonly navV2EnabledSignal = signal<boolean>(this.readInitialNavV2State());

  readonly currentUrl = this.currentUrlSignal.asReadonly();
  readonly badges = this.badgesSignal.asReadonly();
  readonly attentionPoints = this.attentionSignal.asReadonly();
  readonly isNavigationV2Enabled = this.navV2EnabledSignal.asReadonly();

  /** Modules filtered by the logged-in user's permissions. Modules with 0 visible features are hidden. */
  readonly visibleModules = computed<readonly AppModule[]>(() => {
    const perms = this.permissionsSignal();
    return this.filterModulesByPermissions(APP_MODULES, perms);
  });

  readonly isHomeActive = computed<boolean>(() => {
    const path = this.currentUrlSignal();
    return path === '/' || path === '/home' || path.startsWith('/home/') || path === '/modules';
  });

  readonly activeModule = computed<AppModule | null>(() => {
    if (this.isHomeActive()) {
      return null;
    }
    return findModuleByUrl(this.currentUrlSignal(), this.visibleModules());
  });

  readonly activeFeature = computed<AppFeatureLink | null>(() => {
    const match = findFeatureByUrl(this.currentUrlSignal(), this.visibleModules());
    return match?.feature ?? null;
  });

  constructor() {
    this.permissionsService.permissions$
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe((permMap) => {
        this.permissionsSignal.set(new Set(Object.keys(permMap || {})));
      });

    this.router.events
      .pipe(
        filter((e): e is NavigationEnd => e instanceof NavigationEnd),
        takeUntilDestroyed(this.destroyRef),
      )
      .subscribe((e) => {
        this.currentUrlSignal.set(normalizeUrlPath(e.urlAfterRedirects || e.url));
      });
  }

  /** Computes visible modules for an arbitrary permission set (used by runtime and unit tests). */
  filterModulesByPermissions(
    modules: readonly AppModule[],
    userPermissions: ReadonlySet<string>,
  ): AppModule[] {
    const result: AppModule[] = [];
    for (const mod of modules) {
      const visibleSections: AppModuleSection[] = [];
      for (const section of mod.sections) {
        const visibleItems = section.items.filter(
          (item) =>
            !item.hidden &&
            (item.permissions.length === 0 ||
              item.permissions.some((p) => userPermissions.has(p))),
        );
        if (visibleItems.length > 0) {
          visibleSections.push({ title: section.title, items: visibleItems });
        }
      }
      if (visibleSections.length > 0) {
        result.push({ ...mod, sections: visibleSections });
      }
    }
    return result;
  }

  getBadgeCount(badgeKey?: string): number {
    if (!badgeKey) {
      return 0;
    }
    return this.badgesSignal()[badgeKey] ?? 0;
  }

  getAttentionForModule(moduleId: AppModuleId): readonly NavigationAttentionPoint[] {
    return this.attentionSignal().filter((a) => a.moduleId === moduleId);
  }

  /** Fetches aggregated feature badges and attention points from the backend in two single calls. */
  refreshNavigationData(): void {
    const base = environment.apiUrl;
    this.http
      .get<ApiResponse<Record<string, number>> | Record<string, number>>(`${base}/api/v1/navigation/badges`)
      .pipe(catchError(() => of({})))
      .subscribe((res) => {
        const payload = this.unwrapData<Record<string, number>>(res, {});
        this.badgesSignal.set(payload ?? {});
      });

    this.http
      .get<ApiResponse<NavigationAttentionPoint[]> | NavigationAttentionPoint[]>(`${base}/api/v1/navigation/attention`)
      .pipe(catchError(() => of([])))
      .subscribe((res) => {
        const payload = this.unwrapData<NavigationAttentionPoint[]>(res, []);
        this.attentionSignal.set(Array.isArray(payload) ? payload : []);
      });
  }

  /** Syncs the ui.navigation.v2 toggle with the backend parameter unless a local test override is set. */
  syncNavigationV2Parameter(): void {
    if (this.hasLocalOverride()) {
      return;
    }
    this.http
      .get<ApiResponse<boolean> | boolean>(`${environment.apiUrl}/api/parameters/enabled/UI_NAVIGATION_V2`)
      .pipe(catchError(() => of(NAV_V2_DEFAULT)))
      .subscribe((res) => {
        const enabled = this.unwrapData<boolean>(res, NAV_V2_DEFAULT);
        if (typeof enabled === 'boolean') {
          this.navV2EnabledSignal.set(enabled);
        }
      });
  }

  setLocalNavigationV2Override(enabled: boolean | null): void {
    try {
      if (enabled === null) {
        localStorage.removeItem(NAV_V2_OVERRIDE_STORAGE_ENTRY);
        this.navV2EnabledSignal.set(NAV_V2_DEFAULT);
        this.syncNavigationV2Parameter();
      } else {
        localStorage.setItem(NAV_V2_OVERRIDE_STORAGE_ENTRY, String(enabled));
        this.navV2EnabledSignal.set(enabled);
      }
    } catch {
      this.navV2EnabledSignal.set(enabled ?? NAV_V2_DEFAULT);
    }
  }

  private hasLocalOverride(): boolean {
    try {
      return localStorage.getItem(NAV_V2_OVERRIDE_STORAGE_ENTRY) !== null;
    } catch {
      return false;
    }
  }

  private readInitialNavV2State(): boolean {
    try {
      const stored = localStorage.getItem(NAV_V2_OVERRIDE_STORAGE_ENTRY);
      if (stored === 'false') {
        return false;
      }
      if (stored === 'true') {
        return true;
      }
    } catch {
      // Ignore storage access error
    }
    return NAV_V2_DEFAULT;
  }

  private unwrapData<T>(response: ApiResponse<T> | T | null | undefined, fallback: T): T {
    if (response && typeof response === 'object' && 'data' in response && response.data !== undefined) {
      return response.data;
    }
    return (response as T) ?? fallback;
  }
}
