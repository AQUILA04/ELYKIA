import { Injectable } from '@angular/core';
import { AuthService } from '../auth.service';
import { RmLocalStore } from './rm-local-store.service';
import {
  RmCarnetGapItem,
  RmFieldVisitPayload,
  RmPendingCashView,
  RmTontineEnrolmentItem,
} from './rm-hub-api.service';

export interface RmCachedSnapshot<T> {
  updatedAt: string;
  data: T;
}

export interface RmPendingPromiseItem {
  id: number;
  creditId: number;
  clientName: string;
  creditReference: string;
  promisedAmount: number;
  dueDate: string;
  status: string;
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
 * Toutes les clés sont isolées par l'utilisateur connecté (`AuthService.currentUser.username`).
 */
@Injectable({ providedIn: 'root' })
export class RmHubCacheService {
  constructor(
    private readonly store: RmLocalStore,
    private readonly auth: AuthService
  ) {}

  private scopeKey(suffix: string): string {
    const username = (this.auth.currentUser?.username || 'anonymous').trim().toLowerCase();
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
    return next;
  }

  private async readSnapshot<T>(suffix: string): Promise<RmCachedSnapshot<T> | null> {
    const raw = await this.store.loadScope(this.scopeKey(suffix));
    if (!raw) {
      return null;
    }
    try {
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
    await this.store.saveScope(this.scopeKey(suffix), JSON.stringify(snapshot));
    return snapshot;
  }
}
