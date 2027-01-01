import { Injectable, inject } from '@angular/core';
import {
  HttpErrorResponse,
  HttpEvent,
  HttpHandler,
  HttpInterceptor,
  HttpRequest,
} from '@angular/common/http';
import { Observable, catchError, throwError } from 'rxjs';
import {
  MOBILE_ACTIVITY_LOG_PATH,
  MobileActivityJournalService,
} from './mobile-activity-journal.service';
import { MobileTelemetryContextService } from './mobile-telemetry-context.service';

/** Ping de disponibilité : son échec est l'état normal hors ligne. */
const HEALTH_CHECK_PATH = '/actuator/health';
/** Un même échec (méthode, chemin, statut) n'est journalisé qu'une fois par fenêtre. */
export const HTTP_ERROR_DEDUP_WINDOW_MS = 5 * 60_000;

@Injectable()
export class MobileTelemetryInterceptor implements HttpInterceptor {
  private readonly ctx = inject(MobileTelemetryContextService);
  private readonly journal = inject(MobileActivityJournalService);
  private readonly lastReportedAt = new Map<string, number>();

  intercept(req: HttpRequest<unknown>, next: HttpHandler): Observable<HttpEvent<unknown>> {
    const url = req.url || '';
    const ignoreErrors = url.includes(MOBILE_ACTIVITY_LOG_PATH) || url.includes(HEALTH_CHECK_PATH);
    const started = Date.now();
    const requestId = this.ctx.createUuid();

    const cloned = req.clone({
      setHeaders: {
        'X-Elykia-Device-Id': this.ctx.getDeviceId(),
        'X-Elykia-Session-Id': this.ctx.sessionId,
        'X-Request-Id': requestId,
        'X-Elykia-Platform': this.ctx.platform,
        'X-Elykia-App-Version': this.ctx.appVersion,
      },
    });

    return next.handle(cloned).pipe(
      catchError((error: unknown) => {
        if (!ignoreErrors) {
          this.reportHttpError(cloned, error, Date.now() - started);
        }
        return throwError(() => error);
      }),
    );
  }

  private reportHttpError(req: HttpRequest<unknown>, error: unknown, durationMs: number): void {
    const status = error instanceof HttpErrorResponse ? error.status : 0;
    const path = this.normalizePath(req.url);
    const key = `${req.method} ${path} ${status}`;
    const now = Date.now();
    const previous = this.lastReportedAt.get(key);
    if (previous !== undefined && now - previous < HTTP_ERROR_DEDUP_WINDOW_MS) {
      return;
    }
    this.lastReportedAt.set(key, now);
    const message =
      error instanceof HttpErrorResponse
        ? `${req.method} ${path} → ${status}`
        : `${req.method} ${path} → network error`;

    this.journal.track('HTTP_ERROR', 'ERROR', {
      message,
      httpStatus: status,
      method: req.method,
      path,
      durationMs,
    });
  }

  private normalizePath(url: string): string {
    try {
      const u = new URL(url, 'https://local.invalid');
      return u.pathname.replace(/\/\d+/g, '/:id');
    } catch {
      return (url || '').split('?')[0].replace(/\/\d+/g, '/:id');
    }
  }
}
