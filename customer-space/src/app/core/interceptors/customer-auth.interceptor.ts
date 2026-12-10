import { Injectable, Injector } from '@angular/core';
import {
  HttpErrorResponse,
  HttpInterceptor,
  HttpRequest,
  HttpHandler,
  HttpEvent,
} from '@angular/common/http';
import { Observable, from, throwError } from 'rxjs';
import { catchError, switchMap } from 'rxjs/operators';
import { CustomerSessionService } from '../../shared/services/customer-session.service';
import { CustomerAuthConfigService } from '../services/customer-auth-config.service';

const PUBLIC_CUSTOMER_AUTH_MARKERS = [
  '/auth/login',
  '/auth/refresh',
  '/auth/register',
  '/auth/check-phone',
  '/auth/send-otp',
  '/auth/verify-otp',
  '/auth/setup-pin',
  '/auth/reset-pin',
  '/api/auth/config',
];

/**
 * Intercepteur HTTP — injecte le Bearer token du client dans chaque requête
 * et tente un renouvellement silencieux unique sur 401 si un refreshToken est disponible.
 */
@Injectable()
export class CustomerAuthInterceptor implements HttpInterceptor {
  constructor(
    private session: CustomerSessionService,
    private injector: Injector,
  ) {}

  intercept(req: HttpRequest<unknown>, next: HttpHandler): Observable<HttpEvent<unknown>> {
    const isAuthUrl = PUBLIC_CUSTOMER_AUTH_MARKERS.some((m) => (req.url || '').includes(m));
    const token = this.session.currentSession?.token;
    let authReq = req;
    if (token && !isAuthUrl && !req.headers.has('Authorization')) {
      authReq = req.clone({ setHeaders: { Authorization: `Bearer ${token}` } });
    }

    return next.handle(authReq).pipe(
      catchError((error: unknown) => {
        if (
          error instanceof HttpErrorResponse &&
          error.status === 401 &&
          !isAuthUrl &&
          this.session.currentSession?.refreshToken
        ) {
          const authConfig = this.injector.get(CustomerAuthConfigService);
          return from(authConfig.refreshSession()).pipe(
            switchMap((renewed) => {
              if (!renewed) {
                return throwError(() => error);
              }
              const nextToken = this.session.currentSession?.token;
              const retried = nextToken
                ? req.clone({ setHeaders: { Authorization: `Bearer ${nextToken}` } })
                : req;
              return next.handle(retried);
            }),
          );
        }
        return throwError(() => error);
      }),
    );
  }
}
