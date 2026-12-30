import { Injectable } from '@angular/core';
import { AuthService } from '../auth.service';
import { RmLocalStore } from './rm-local-store.service';
import {
  RmCarnetGapItem,
  RmFieldVisitPayload,
  RmPendingCashView,
  RmPendingPromiseItem,
  RmTontineEnrolmentItem,
} from './rm-hub-api.service';

export type { RmPendingPromiseItem } from './rm-hub-api.service';

export interface RmCachedSnapshot<T> {
  updatedAt: string;
  data: T;
}

export interface RmLocalVisitEntry {
  localId: string;
  creditId: number;
  channel: RmFieldVisitPayload['channel'];
  outcome: RmFieldVisitPayload['outcome'];
  promisedAmount?: number;
  promiseDueDate?: string;
  note?: string;
  status: 'online' | 'offline';
  createdAt: string;
}

export type RmCarnetGapQueue = 'PENDING' | 'REJECTED' | 'ACCEPTED' | 'ESCALATED';

const MAX_LOCAL_VISITS = 50;

/**
 * Miroir SQLite local-first (table `rm_scope` gérée par `RmLocalStore`) pour l'Espace RM Complet.
 * Toutes les clés sont strictement isolées par l'utilisateur connecté (`AuthService.currentUser.username`).
 * Si aucun utilisateur n'est connecté, aucune lecture/écriture n'est effectuée afin d'éviter toute fuite.
 */
@Injectable({ providedIn: 'root' })
export class RmHubCacheService {
  constructor(
    private readonly store: RmLocalStore,
    private readonly auth: AuthService
  ) {}

  watchRestore(reload: () => Promise<void>): void {
    this.store.watchRestore(reload);
  }

  private scopeKey(suffix: string): string | null {
    const username = this.auth.currentUser?.username?.trim().toLowerCase();
    if (!username) {
      return null;
    }
    return `rm_hub:${username}:${suffix}`;
  }

  async loadPendingCash(): Promise<RmCachedSnapshot<RmPendingCashView> | null> {
    return this.readSnapshot<RmPendingCashView>('cash');
  }

  async savePendingCash(data: RmPendingCashView): Promise<RmCachedSnapshot<RmPendingCashView>> {
    return this.writeSnapshot('cash', data);
  }

  async loadCarnetGaps(queue: RmCarnetGapQueue): Promise<RmCachedSnapshot<RmCarnetGapItem[]> | null> {
    return this.readSnapshot<RmCarnetGapItem[]>(`gaps:${queue}`);
  }

  async saveCarnetGaps(
    queue: RmCarnetGapQueue,
    data: RmCarnetGapItem[]
  ): Promise<RmCachedSnapshot<RmCarnetGapItem[]>> {
    return this.writeSnapshot(`gaps:${queue}`, data);
  }

  async loadTontineEnrolments(): Promise<RmCachedSnapshot<RmTontineEnrolmentItem[]> | null> {
    return this.readSnapshot<RmTontineEnrolmentItem[]>('tontine');
  }

  async saveTontineEnrolments(
    data: RmTontineEnrolmentItem[]
  ): Promise<RmCachedSnapshot<RmTontineEnrolmentItem[]>> {
    return this.writeSnapshot('tontine', data);
  }

  async loadPendingPromises(): Promise<RmCachedSnapshot<RmPendingPromiseItem[]> | null> {
    return this.readSnapshot<RmPendingPromiseItem[]>('promises');
  }

  async savePendingPromises(
    data: RmPendingPromiseItem[]
  ): Promise<RmCachedSnapshot<RmPendingPromiseItem[]>> {
    return this.writeSnapshot('promises', data);
  }

  async loadLocalVisits(): Promise<RmLocalVisitEntry[]> {
    const snap = await this.readSnapshot<RmLocalVisitEntry[]>('local_visits');
    return snap?.data ?? [];
  }

  async appendLocalVisit(entry: RmLocalVisitEntry): Promise<RmLocalVisitEntry[]> {
    const existing = await this.loadLocalVisits();
    const next = [entry, ...existing.filter((e) => e.localId !== entry.localId)].slice(
      0,
      MAX_LOCAL_VISITS
    );
    await this.writeSnapshot('local_visits', next);
    await this.persistVisit(entry);
    return next;
  }

  async persistRemittance(localId: string, payload: unknown, status: string): Promise<void> {
    const username = this.currentUsername();
    if (!username) {
      return;
    }
    try {
      await this.store.upsertRemittance(username, localId, payload, status, new Date().toISOString());
    } catch {
      // La file Sync v2 reste la source d'envoi si la table locale est indisponible.
    }
  }

  async persistEnrolment(localId: string, payload: unknown, status: string): Promise<void> {
    const username = this.currentUsername();
    if (!username) {
      return;
    }
    try {
      await this.store.upsertEnrolment(username, localId, payload, status, new Date().toISOString());
    } catch {
      // La file Sync v2 reste la source d'envoi si la table locale est indisponible.
    }
  }

  private currentUsername(): string | null {
    const username = this.auth.currentUser?.username?.trim().toLowerCase();
    return username || null;
  }

  private async persistVisit(entry: RmLocalVisitEntry): Promise<void> {
    const username = this.currentUsername();
    if (!username) {
      return;
    }
    try {
      await this.store.upsertVisit(username, entry.localId, entry.creditId, entry, entry.status, entry.createdAt);
      if (entry.outcome === 'PROMISE_TO_PAY' && entry.promisedAmount && entry.promiseDueDate) {
        await this.store.upsertPromise(
          username,
          `promise_${entry.localId}`,
          entry.creditId,
          entry,
          entry.status,
          entry.createdAt
        );
      }
    } catch {
      // Le journal rm_scope reste lisible si la table dédiée n'est pas encore migrée.
    }
  }

  async markLocalVisitsSynced(syncedLocalIds: Iterable<string>): Promise<RmLocalVisitEntry[]> {
    const idSet = new Set(syncedLocalIds);
    const existing = await this.loadLocalVisits();
    if (!idSet.size || !existing.length) {
      return existing;
    }
    let changed = false;
    const next = existing.map((entry) => {
      if (entry.status !== 'online' && idSet.has(entry.localId)) {
        changed = true;
        return { ...entry, status: 'online' as const };
      }
      return entry;
    });
    if (changed) {
      await this.writeSnapshot('local_visits', next);
    }
    return next;
  }

  private async readSnapshot<T>(suffix: string): Promise<RmCachedSnapshot<T> | null> {
    const key = this.scopeKey(suffix);
    if (!key) {
      return null;
    }
    try {
      const raw = await this.store.loadScope(key);
      if (!raw) {
        return null;
      }
      const parsed = JSON.parse(raw) as RmCachedSnapshot<T>;
      if (!parsed || typeof parsed !== 'object' || !('data' in parsed)) {
        return null;
      }
      return parsed;
    } catch {
      return null;
    }
  }

  private async writeSnapshot<T>(suffix: string, data: T): Promise<RmCachedSnapshot<T>> {
    const snapshot: RmCachedSnapshot<T> = {
      updatedAt: new Date().toISOString(),
      data,
    };
    const key = this.scopeKey(suffix);
    if (!key) {
      return snapshot;
    }
    try {
      await this.store.saveScope(key, JSON.stringify(snapshot));
    } catch {
      // Dégradation silencieuse : l'état mémoire reste cohérent si SQLite est indisponible.
    }
    return snapshot;
  }
}
