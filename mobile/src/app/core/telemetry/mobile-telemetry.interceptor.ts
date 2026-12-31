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

@Injectable()
export class MobileTelemetryInterceptor implements HttpInterceptor {
  private readonly ctx = inject(MobileTelemetryContextService);
  private readonly journal = inject(MobileActivityJournalService);

  intercept(req: HttpRequest<unknown>, next: HttpHandler): Observable<HttpEvent<unknown>> {
    const isActivityLog = (req.url || '').includes(MOBILE_ACTIVITY_LOG_PATH);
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
        if (!isActivityLog) {
          this.reportHttpError(cloned, error, Date.now() - started);
        }
        return throwError(() => error);
      }),
    );
  }

  private reportHttpError(req: HttpRequest<unknown>, error: unknown, durationMs: number): void {
    const status = error instanceof HttpErrorResponse ? error.status : 0;
    const path = this.normalizePath(req.url);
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
