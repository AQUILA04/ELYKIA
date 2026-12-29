import { Injectable, Injector } from '@angular/core';
import { HttpErrorResponse, HttpEvent, HttpHandler, HttpInterceptor, HttpRequest } from '@angular/common/http';
import { Observable, from, throwError } from 'rxjs';
import { catchError, switchMap } from 'rxjs/operators';
import { Router } from '@angular/router';
import { AuthService } from '@features/auth/service/auth.service';
import { AlertService } from '@shared/service/alert.service';
import { SessionExpiryState } from '@shared/service/session-expiry.state';
import { TokenStorageService } from '@shared/service/token-storage.service';

/** Endpoints d'authentification/protocole : ne jamais injecter un Bearer ou fermer la session sur 401. */
const PUBLIC_AUTH_URL_MARKERS = [
  '/api/auth/signin',
  '/api/auth/signup',
  '/api/auth/config',
  '/api/auth/refreshtoken',
  '/oauth2/token',
  '/oauth2/revoke',
  '/protocol/openid-connect/token',
];

@Injectable()
export class AuthInterceptor implements HttpInterceptor {
  /** Jeton déjà traité : une rafale de 401 ne déconnecte qu'une fois. */
  private handledToken: string | null = null;

  constructor(
    private tokenStorage: TokenStorageService,
    private injector: Injector
  ) {}

  intercept(req: HttpRequest<any>, next: HttpHandler): Observable<HttpEvent<any>> {
    let authReq = req;
    const isPublicAuthUrl = PUBLIC_AUTH_URL_MARKERS.some((marker) => (req.url || '').includes(marker));

    const token = this.tokenStorage.getToken();
    if (token != null && !isPublicAuthUrl && !req.headers.has('Authorization')) {
      authReq = req.clone({
        headers: req.headers.set('Authorization', `Bearer ${token}`)
      });
    }
    const agencyId = this.tokenStorage.getAgencyId();
    if (agencyId && !isPublicAuthUrl && !authReq.headers.has('X-Agency-Id')) {
      authReq = authReq.clone({
        headers: authReq.headers.set('X-Agency-Id', agencyId)
      });
    }

    return next.handle(authReq).pipe(
      catchError((error: HttpErrorResponse) => {
        if (error.status === 401) {
          const sentToken = this.bearerToken(authReq);
          if (sentToken && this.shouldEndSession(authReq, sentToken)) {
            const authService = this.injector.get(AuthService);
            const hasRefreshToken = typeof this.tokenStorage.getRefreshToken === 'function'
              && !!this.tokenStorage.getRefreshToken();
            if (hasRefreshToken && typeof authService.refreshAccessToken === 'function') {
              return from(authService.refreshAccessToken()).pipe(
                switchMap((renewed) => {
                  if (!renewed) {
                    this.endSessionOnce(sentToken);
                    return throwError(() => error);
                  }
                  const newToken = this.tokenStorage.getToken();
                  const retriedReq = newToken
                    ? req.clone({ headers: req.headers.set('Authorization', `Bearer ${newToken}`) })
                    : req;
                  return next.handle(retriedReq).pipe(
                    catchError((retryErr: HttpErrorResponse) => {
                      if (retryErr.status === 401 && newToken) {
                        this.endSessionOnce(newToken);
                      }
                      return throwError(() => retryErr);
                    })
                  );
                })
              );
            }
            this.endSessionOnce(sentToken);
          }
        }
        return throwError(() => error);
      })
    );
  }

  private bearerToken(req: HttpRequest<any>): string | null {
    const header = req.headers.get('Authorization');
    if (!header?.startsWith('Bearer ')) {
      return null;
    }
    const token = header.substring('Bearer '.length).trim();
    return token.length > 0 ? token : null;
  }

  private shouldEndSession(req: HttpRequest<any>, sentToken: string): boolean {
    const url = req.url || '';
    if (PUBLIC_AUTH_URL_MARKERS.some((marker) => url.includes(marker))) {
      return false;
    }

    const current = this.tokenStorage.getToken();
    // Une reconnexion a déjà remplacé le jeton : ce 401 appartient à l'ancienne session.
    if (current && current !== sentToken) {
      return false;
    }

    const path = this.injector.get(Router).url.split('?')[0];
    if ((path === '/login' || path.startsWith('/login/') || path.startsWith('/auth/callback')) && !current) {
      return false;
    }

    return true;
  }

  private endSessionOnce(sentToken: string): void {
    if (this.handledToken === sentToken) {
      return;
    }
    this.handledToken = sentToken;

    this.injector.get(SessionExpiryState).begin();
    this.injector.get(AlertService).notifySessionExpired();
    this.injector.get(AuthService).logout();
  }
}
