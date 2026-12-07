import { Injectable } from '@angular/core';
import { HttpErrorResponse } from '@angular/common/http';
import { ConnectivityService } from './connectivity.service';
import { HybridSyncPreferenceService } from './hybrid-sync-preference.service';
import { LoggerService } from './logger.service';
import { toUserErrorMessage } from '../utils/user-error-message.util';
import {
  OnlineFirstWriteResult,
  OnlineWriteError,
  WriteErrorKind,
  WritePersistenceMode
} from './online-first-write.types';

export interface OnlineFirstWriteOptions<T> {
  entityLabel: string;
  saveOffline: () => Promise<T>;
  saveOnline: () => Promise<T>;
  forceOffline?: boolean;
}

@Injectable({
  providedIn: 'root'
})
export class OnlineFirstWriteCoordinator {
  constructor(
    private readonly connectivityService: ConnectivityService,
    private readonly hybridSyncPreferenceService: HybridSyncPreferenceService,
    private readonly log: LoggerService
  ) {}

  async executeWrite<T>(options: OnlineFirstWriteOptions<T>): Promise<OnlineFirstWriteResult<T>> {
    const hybridEnabled = await this.hybridSyncPreferenceService.isHybridSyncEnabled();
    const shouldTryOnline = hybridEnabled && !options.forceOffline;
    void this.log.log(
      `[OnlineFirstWrite] ${options.entityLabel} : mode hybride=${hybridEnabled}, hors ligne forcé=${options.forceOffline === true}`
    );

    if (shouldTryOnline) {
      const reachable = await this.connectivityService.checkBackendReachable(
        false,
        ConnectivityService.WRITE_PING_MAX_AGE_MS
      );
      void this.log.log(`[OnlineFirstWrite] ${options.entityLabel} : serveur joignable=${reachable}`);
      if (reachable) {
        const startedAt = Date.now();
        try {
          const data = await options.saveOnline();
          void this.log.log(
            `[OnlineFirstWrite] ${options.entityLabel} saved online in ${Date.now() - startedAt}ms`
          );
          return { data, mode: 'online' };
        } catch (error) {
          if (this.isBusinessError(error)) {
            void this.log.log(
              `[OnlineFirstWrite] ${options.entityLabel} refusé par le serveur (pas de repli hors ligne) : ${this.extractErrorMessage(error)}`
            );
            throw new OnlineWriteError(
              WriteErrorKind.BUSINESS,
              this.extractErrorMessage(error),
              error instanceof HttpErrorResponse ? error.status : (error as OnlineWriteError).status
            );
          }
          void this.log.log(
            `[OnlineFirstWrite] ${options.entityLabel} online failed (network), fallback offline: ${this.extractErrorMessage(error)}`
          );
        }
      }
    }

    const data = await options.saveOffline();
    void this.log.log(`[OnlineFirstWrite] ${options.entityLabel} saved offline`);
    return { data, mode: 'offline' as WritePersistenceMode };
  }

  isBusinessError(error: unknown): boolean {
    if (error instanceof OnlineWriteError) {
      return error.kind === WriteErrorKind.BUSINESS;
    }
    if (error instanceof HttpErrorResponse) {
      // 0 = réseau ; 401 = jeton expiré : ce n'est pas un refus métier, la saisie
      // doit être enregistrée en local pour être envoyée après ré-authentification.
      // 408 / 429 : délai dépassé ou serveur saturé, la saisie ne doit pas être perdue.
      if (error.status === 0 || error.status === 401 || error.status === 408 || error.status === 429) {
        return false;
      }
      return error.status >= 400 && error.status < 500;
    }
    return false;
  }

  extractErrorMessage(error: unknown): string {
    if (error instanceof OnlineWriteError) {
      return error.message;
    }
    // Message du backend (`Response.message`), jamais le texte technique d'Angular.
    return toUserErrorMessage(error, 'Une erreur est survenue lors de l\'enregistrement.');
  }
}
