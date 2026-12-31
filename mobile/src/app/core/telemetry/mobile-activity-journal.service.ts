import { Injectable, Injector, OnDestroy, inject } from '@angular/core';
import { HttpBackend, HttpClient, HttpErrorResponse, HttpHeaders } from '@angular/common/http';
import { App } from '@capacitor/app';
import { Capacitor } from '@capacitor/core';
import { Network } from '@capacitor/network';
import { firstValueFrom, timeout } from 'rxjs';
import { environment } from '../../../environments/environment';
import { AuthService } from '../services/auth.service';
import {
  ANONYMOUS_PRE_AUTH_EVENTS,
  MobileActivityCategory,
  MobileActivityEventType,
  MobileActivityProps,
  MobileQueuedActivityEvent,
} from './mobile-activity-event.types';
import { MobileActivityQueueRepository } from './mobile-activity-queue.repository';
import { normalizeScreenRoute, sanitizeMobileActivityProps } from './mobile-activity-sanitize';
import { MobileTelemetryContextService } from './mobile-telemetry-context.service';

export const MOBILE_ACTIVITY_LOG_PATH = '/api/v2/mobile/activity-logs';
const BATCH_SIZE = 50;
const FLUSH_INTERVAL_MS = 30_000;
const MAX_BACKOFF_MS = 5 * 60_000;
/** Sans délai maximal, une requête restée sans réponse bloquerait tous les envois suivants. */
export const SEND_TIMEOUT_MS = 15_000;
/** Refus liés au contenu : renvoyer le même événement ne changera rien. */
const INVALID_EVENT_STATUSES = [400, 413, 422];
/** Autant d'erreurs 500 sans un seul succès : le serveur est en panne, pas l'événement. */
const MAX_FAILURES_WITHOUT_SUCCESS = 5;

@Injectable({ providedIn: 'root' })
export class MobileActivityJournalService implements OnDestroy {
  private http: HttpClient | null = null;
  private readonly injector = inject(Injector);
  private readonly ctx = inject(MobileTelemetryContextService);
  private readonly queueRepo = inject(MobileActivityQueueRepository);

  private flushTimer: ReturnType<typeof setInterval> | null = null;
  private flushing = false;
  private initialized = false;
  private appActive = true;
  private consecutiveFailures = 0;
  private nextAllowedFlushAt = 0;
  private lastScreenTracked: string | null = null;

  private appStateHandle: { remove: () => Promise<void> } | null = null;
  private networkHandle: { remove: () => Promise<void> } | null = null;
  private visibilityHandler: (() => void) | null = null;
  private onlineHandler: (() => void) | null = null;
  private rejectionHandler: ((event: PromiseRejectionEvent) => void) | null = null;

  private getHttp(): HttpClient {
    if (!this.http) {
      this.http = new HttpClient(this.injector.get(HttpBackend));
    }
    return this.http;
  }

  private getAuthService(): AuthService | null {
    try {
      return this.injector.get(AuthService, null);
    } catch {
      return null;
    }
  }

  private getAccessToken(): string | null {
    return this.getAuthService()?.currentUser?.accessToken ?? null;
  }

  private async trySilentTokenRefresh(): Promise<boolean> {
    try {
      const auth = this.getAuthService();
      if (!auth || typeof auth.refreshAccessToken !== 'function') {
        return false;
      }
      return await auth.refreshAccessToken();
    } catch {
      return false;
    }
  }

  private isTelemetryEnabled(): boolean {
    const env = environment as { telemetryEnabled?: boolean };
    return env.telemetryEnabled !== false;
  }

  async init(): Promise<void> {
    if (this.initialized || !this.isTelemetryEnabled()) {
      return;
    }
    this.initialized = true;
    await this.ctx.refreshDeviceId();

    this.track('APP_OPEN', 'AUTH', {
      platform: this.ctx.platform,
      appVersion: this.ctx.appVersion,
    });

    this.startTimer();

    if (typeof document !== 'undefined') {
      this.visibilityHandler = () => {
        this.appActive = document.visibilityState !== 'hidden';
        if (!this.appActive) {
          this.stopTimer();
          void this.flush();
        } else {
          this.startTimer();
          void this.flush();
        }
      };
      document.addEventListener('visibilitychange', this.visibilityHandler);
    }

    if (typeof window !== 'undefined') {
      this.onlineHandler = () => {
        this.resetBackoff();
        void this.flush();
      };
      window.addEventListener('online', this.onlineHandler);

      this.rejectionHandler = (event: PromiseRejectionEvent) => {
        const reason = event?.reason;
        const msg = reason instanceof Error ? reason.message : String(reason ?? 'Unhandled rejection');
        this.track('UNHANDLED_REJECTION', 'ERROR', {
          message: msg.slice(0, 500),
        });
      };
      window.addEventListener('unhandledrejection', this.rejectionHandler);
    }

    if (Capacitor.isNativePlatform()) {
      try {
        this.appStateHandle = await App.addListener('appStateChange', ({ isActive }) => {
          this.appActive = isActive;
          if (!isActive) {
            this.stopTimer();
            void this.flush();
          } else {
            this.startTimer();
            this.resetBackoff();
            void this.flush();
          }
        });
      } catch {
        // App plugin unavailable
      }
      try {
        this.networkHandle = await Network.addListener('networkStatusChange', ({ connected }) => {
          if (connected) {
            this.resetBackoff();
            void this.flush();
          }
        });
      } catch {
        // Network plugin unavailable
      }
    }
  }

  ngOnDestroy(): void {
    this.stopTimer();
    if (this.visibilityHandler && typeof document !== 'undefined') {
      document.removeEventListener('visibilitychange', this.visibilityHandler);
    }
    if (this.onlineHandler && typeof window !== 'undefined') {
      window.removeEventListener('online', this.onlineHandler);
    }
    if (this.rejectionHandler && typeof window !== 'undefined') {
      window.removeEventListener('unhandledrejection', this.rejectionHandler);
    }
    void this.appStateHandle?.remove();
    void this.networkHandle?.remove();
  }

  bindUser(username: string, actorProfil?: string | null): void {
    this.ctx.setUser(username, actorProfil ?? null);
    this.resetBackoff();
    void this.flush();
  }

  unbindUser(): void {
    this.ctx.clearUser();
  }

  setScreen(rawUrl: string): void {
    const normalized = normalizeScreenRoute(rawUrl);
    if (!normalized || normalized === this.lastScreenTracked) {
      return;
    }
    this.lastScreenTracked = normalized;
    this.ctx.setScreen(normalized);
    this.track('SCREEN_VIEW', 'NAVIGATION', { screen: normalized });
  }

  track(
    eventType: MobileActivityEventType,
    category: MobileActivityCategory,
    props?: MobileActivityProps,
  ): void {
    if (!this.isTelemetryEnabled()) {
      return;
    }

    const sanitizedMeta = sanitizeMobileActivityProps(props as Record<string, unknown> | undefined);
    const screen =
      typeof props?.screen === 'string' ? normalizeScreenRoute(props.screen) : this.ctx.getScreen();
    const offline = typeof props?.offline === 'boolean' ? props.offline : this.ctx.isOffline();

    const event: MobileQueuedActivityEvent = {
      eventId: this.ctx.createUuid(),
      occurredAt: new Date().toISOString(),
      category,
      eventType,
      entityType: props?.entityType ?? null,
      entityUid: props?.entityUid ?? null,
      offline,
      deviceId: this.ctx.getDeviceId(),
      sessionId: this.ctx.sessionId,
      platform: this.ctx.platform,
      appVersion: this.ctx.appVersion,
      screen,
      httpStatus: typeof props?.httpStatus === 'number' ? props.httpStatus : null,
      message: typeof props?.message === 'string' ? props.message.slice(0, 1000) : null,
      metadata: sanitizedMeta,
    };

    const username = this.ctx.getUsername();
    void this.queueRepo.enqueue(username, event);
  }

  async flush(force = false): Promise<void> {
    if (this.flushing || !this.isTelemetryEnabled() || this.ctx.isOffline()) {
      return;
    }
    if (!force && Date.now() < this.nextAllowedFlushAt) {
      return;
    }

    this.flushing = true;
    try {
      let refreshAttempted = false;

      // Boucle par lots de 50 jusqu'à épuisement de la file autorisée
      while (!this.ctx.isOffline()) {
        const username = this.ctx.getUsername();
        const token = this.getAccessToken();
        const batch = await this.queueRepo.dequeueBatch(username, BATCH_SIZE);
        if (batch.length === 0) {
          this.resetBackoff();
          break;
        }

        // Sans token valide, n'envoyer que les événements pré-auth autorisés
        const sendable = token
          ? batch
          : batch.filter((e) => ANONYMOUS_PRE_AUTH_EVENTS.has(e.eventType));
        if (sendable.length === 0) {
          break;
        }

        let headers = new HttpHeaders({
          'X-Elykia-Device-Id': this.ctx.getDeviceId(),
          'X-Elykia-Session-Id': this.ctx.sessionId,
          'X-Elykia-Platform': this.ctx.platform,
          'X-Elykia-App-Version': this.ctx.appVersion,
        });
        if (token) {
          headers = headers.set('Authorization', `Bearer ${token}`);
        }

        try {
          await this.send(sendable, headers);
          await this.queueRepo.deleteByEventIds(sendable.map((e) => e.eventId));
          this.resetBackoff();
          if (sendable.length < batch.length) {
            break;
          }
        } catch (err) {
          if (err instanceof HttpErrorResponse && err.status === 401) {
            if (!refreshAttempted) {
              refreshAttempted = true;
              const refreshed = await this.trySilentTokenRefresh();
              if (refreshed && this.getAccessToken()) {
                continue;
              }
            }
            // Ne jamais déconnecter l'agent sur la télémétrie ; les logs restent dans SQLite
            this.applyBackoff();
            break;
          }
          // Un lot refusé ne doit pas bloquer la file : on isole l'événement fautif.
          const status = err instanceof HttpErrorResponse ? err.status : 0;
          if (
            (status === 500 || INVALID_EVENT_STATUSES.includes(status)) &&
            (await this.sendOneByOne(sendable, headers))
          ) {
            if (sendable.length < batch.length) {
              break;
            }
            continue;
          }
          this.applyBackoff();
          break;
        }
      }
    } finally {
      this.flushing = false;
    }
  }

  /**
   * Tente un envoi sans faire attendre l'appelant plus de `maxWaitMs` ; l'envoi continue ensuite en
   * arrière-plan et les événements non partis restent dans la file.
   */
  async flushWithin(maxWaitMs: number): Promise<void> {
    let timer: ReturnType<typeof setTimeout> | undefined;
    const deadline = new Promise<void>((resolve) => {
      timer = setTimeout(resolve, maxWaitMs);
    });
    try {
      await Promise.race([this.flush(true).catch(() => undefined), deadline]);
    } finally {
      clearTimeout(timer);
    }
  }

  private async send(events: MobileQueuedActivityEvent[], headers: HttpHeaders): Promise<void> {
    await firstValueFrom(
      this.getHttp()
        .post(`${environment.apiUrl}${MOBILE_ACTIVITY_LOG_PATH}`, { events }, { headers })
        .pipe(timeout(SEND_TIMEOUT_MS)),
    );
  }

  /**
   * Renvoie un lot refusé événement par événement et retire de la file ceux qui sont acceptés ou
   * définitivement refusés. Une erreur 500 n'écarte un événement que si un autre est passé.
   * @returns vrai si la file a avancé.
   */
  private async sendOneByOne(
    events: MobileQueuedActivityEvent[],
    headers: HttpHeaders,
  ): Promise<boolean> {
    const accepted: string[] = [];
    const invalid: string[] = [];
    const failed: string[] = [];
    for (const event of events) {
      try {
        await this.send([event], headers);
        accepted.push(event.eventId);
      } catch (err) {
        const status = err instanceof HttpErrorResponse ? err.status : 0;
        if (INVALID_EVENT_STATUSES.includes(status)) {
          invalid.push(event.eventId);
        } else if (status === 500) {
          failed.push(event.eventId);
          if (accepted.length === 0 && failed.length >= MAX_FAILURES_WITHOUT_SUCCESS) {
            break;
          }
        } else {
          break;
        }
      }
    }
    const done = [...accepted, ...invalid, ...(accepted.length ? failed : [])];
    await this.queueRepo.deleteByEventIds(done);
    return done.length > 0;
  }

  private startTimer(): void {
    if (this.flushTimer) {
      return;
    }
    this.flushTimer = setInterval(() => {
      if (this.appActive && !this.ctx.isOffline()) {
        void this.flush();
      }
    }, FLUSH_INTERVAL_MS);
  }

  private stopTimer(): void {
    if (this.flushTimer) {
      clearInterval(this.flushTimer);
      this.flushTimer = null;
    }
  }

  private resetBackoff(): void {
    this.consecutiveFailures = 0;
    this.nextAllowedFlushAt = 0;
  }

  private applyBackoff(): void {
    this.consecutiveFailures = Math.min(this.consecutiveFailures + 1, 6);
    const delay = Math.min(FLUSH_INTERVAL_MS * Math.pow(2, this.consecutiveFailures - 1), MAX_BACKOFF_MS);
    this.nextAllowedFlushAt = Date.now() + delay;
  }
}
