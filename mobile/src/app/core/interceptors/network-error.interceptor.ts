import { Injectable } from '@angular/core';
import { HttpRequest, HttpHandler, HttpEvent, HttpInterceptor, HttpErrorResponse } from '@angular/common/http';
import { Observable, throwError } from 'rxjs';
import { catchError, switchMap } from 'rxjs/operators';
import { Router } from '@angular/router';
import { NavController } from '@ionic/angular';
import { HealthCheckService } from '../services/health-check.service';
import { LoggerService } from '../services/logger.service';
import { FeedbackService } from '../services/feedback.service';

/** Délai minimal entre deux fenêtres « serveur injoignable » : une rafale de requêtes n'en ouvre qu'une. */
const UNREACHABLE_POPUP_COOLDOWN_MS = 30_000;

@Injectable()
export class NetworkErrorHandlerInterceptor implements HttpInterceptor {

  private unreachablePopupOpen = false;
  private lastUnreachablePopupAt = 0;

  constructor(
    private healthCheckService: HealthCheckService,
    private router: Router,
    private logger: LoggerService,
    private feedback: FeedbackService,
    private navCtrl: NavController
  ) {}

  intercept(request: HttpRequest<unknown>, next: HttpHandler): Observable<HttpEvent<unknown>> {
    return next.handle(request).pipe(
      catchError((error: HttpErrorResponse) => {
        if (error.status === 0 || error.status === 503) {
          // Guard: do not intercept the health-check call itself to prevent infinite recursion.
          if (request.url.includes('/actuator/health')) {
            return throwError(() => error);
          }
          const path = request.url.replace(/^https?:\/\/[^/]+/, '').split('?')[0];
          // Écriture : l'erreur remonte à l'appelant, qui enregistre en local (repli hors ligne).
          if (request.method !== 'GET') {
            void this.logger.log(`[HTTP] échec réseau ${request.method} ${path} status=${error.status} : erreur remontée à l'appelant (repli hors ligne possible)`);
            return throwError(() => error);
          }
          return this.healthCheckService.pingBackend().pipe(
            switchMap(isOnline => {
              void this.logger.log(`[HTTP] échec réseau GET ${path} status=${error.status} ping=${isOnline} -> ${isOnline ? 'erreur remontée' : 'erreur remontée + fenêtre « serveur injoignable »'}`);
              if (!isOnline) {
                this.notifyServerUnreachable(path);
              }
              // L'erreur est toujours renvoyée à l'appelant : la page courante reste en place et décide
              // (affichage des données locales, message). Plus aucune redirection automatique.
              return throwError(() => error);
            })
          );
        }
        return throwError(() => error);
      })
    );
  }

  /**
   * Fenêtre unique et espacée : l'utilisateur garde sa page, ou revient en arrière s'il ne peut pas y rester.
   * Pas de fenêtre quand l'appareil sait déjà qu'il est hors ligne (bandeau « Hors ligne »),
   * ni sur l'écran de connexion.
   */
  private notifyServerUnreachable(path: string): void {
    if (typeof navigator !== 'undefined' && navigator.onLine === false) {
      return;
    }
    if (this.router.url.startsWith('/login')) {
      return;
    }
    const now = Date.now();
    if (this.unreachablePopupOpen || now - this.lastUnreachablePopupAt < UNREACHABLE_POPUP_COOLDOWN_MS) {
      return;
    }
    this.unreachablePopupOpen = true;
    void this.logger.log(`[HTTP] fenêtre « serveur injoignable » affichée (déclenchée par GET ${path}, écran ${this.router.url})`);
    void this.feedback.warning(
      'Le serveur ne répond pas. Vos saisies sont conservées sur le téléphone et seront envoyées à la prochaine synchronisation. '
      + 'Vous pouvez rester sur cet écran ou revenir en arrière.',
      {
        title: 'Serveur injoignable',
        actions: [
          { role: 'back', text: 'Retour' },
          { role: 'stay', text: 'Rester ici', primary: true }
        ]
      }
    ).then(role => {
      void this.logger.log(`[HTTP] fenêtre « serveur injoignable » : choix=${role}`);
      if (role === 'back') {
        void this.navCtrl.back();
      }
    }).catch(() => undefined).finally(() => {
      this.unreachablePopupOpen = false;
      this.lastUnreachablePopupAt = Date.now();
    });
  }
}
