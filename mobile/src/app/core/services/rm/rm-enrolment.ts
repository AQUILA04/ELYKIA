import { Injectable, Optional } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { firstValueFrom } from 'rxjs';
import { environment } from '../../../../environments/environment';
import { ApiResponse } from '../../../models/api-response.model';
import { OnlineFirstWriteCoordinator } from '../online-first-write.coordinator';
import { WritePersistenceMode } from '../online-first-write.types';
import { RmLocalStore } from './rm-local-store.service';
import { RmOfflineOpBase, RmOfflineOpsQueueStore } from './rm-offline-ops-queue.base';
import { MobileActivityJournalService } from '../../telemetry/mobile-activity-journal.service';

export interface RmEnrolmentPayload {
  member: {
    clientId: number;
    sessionId?: number;
    frequency: 'DAILY' | 'WEEKLY' | 'MONTHLY';
    amount: number;
    membershipFeeAmount: number;
    membershipFeeConfirmed: boolean;
  };
  fieldControl?: {
    reference: string;
    observedAt: string;
    months: { year: number; month: number; commercialUsername: string; notebookAmount: number }[];
  };
}

export interface RmEnrolmentOp extends RmOfflineOpBase {
  clientName: string;
  payload: RmEnrolmentPayload;
  createdAt: string;
}

@Injectable({ providedIn: 'root' })
export class RmEnrolmentQueueService extends RmOfflineOpsQueueStore<RmEnrolmentOp> {
  constructor(store: RmLocalStore) {
    super(store, 'rm_enrolment_ops', (a, b) =>
      !a.isSync && !b.isSync && a.payload.member.clientId === b.payload.member.clientId);
  }

  /** Abandon d'une inscription que le serveur refuse. */
  async discard(localId: string): Promise<void> {
    await this.keep(op => op.localId !== localId);
  }
}

@Injectable({ providedIn: 'root' })
export class RmEnrolmentService {
  private readonly url = `${environment.apiUrl}/api/v2/tontine/rm-enrolments`;

  constructor(
    private readonly http: HttpClient,
    private readonly queue: RmEnrolmentQueueService,
    private readonly coordinator: OnlineFirstWriteCoordinator,
    @Optional() private readonly activityJournal?: MobileActivityJournalService
  ) {}

  async enrol(clientName: string, payload: RmEnrolmentPayload): Promise<WritePersistenceMode> {
    const op: RmEnrolmentOp = {
      localId: `enr-${Date.now()}-${Math.random().toString(36).slice(2, 8)}`,
      clientName,
      payload,
      createdAt: new Date().toISOString(),
      isSync: false,
      lastError: null
    };
    const result = await this.coordinator.executeWrite<boolean>({
      entityLabel: `RmEnrolment:${payload.member.clientId}`,
      saveOnline: async () => {
        await this.send(payload);
        await this.queue.upsert({ ...op, isSync: true });
        return true;
      },
      saveOffline: async () => {
        await this.queue.upsert(op);
        return false;
      }
    });
    this.activityJournal?.track('RM_TONTINE_ENROLLED', 'RM_ACTION', {
      entityType: 'RM_TONTINE_ENROL',
      entityUid: op.localId,
      offline: result.mode === 'offline',
      clientId: payload.member.clientId,
      amount: payload.member.amount,
      frequency: payload.member.frequency,
    });
    return result.mode;
  }

  async syncPending(): Promise<{ synced: number; failed: number; errors: string[] }> {
    let synced = 0;
    const errors: string[] = [];
    for (const op of await this.queue.listPending()) {
      try {
        await this.send(op.payload);
        await this.queue.markSynced(op.localId);
        synced += 1;
      } catch (error) {
        const message = this.coordinator.extractErrorMessage(error);
        errors.push(`${op.clientName} : ${message}`);
        await this.queue.markError(op.localId, message);
      }
    }
    return { synced, failed: errors.length, errors };
  }

  private async send(payload: RmEnrolmentPayload): Promise<void> {
    await firstValueFrom(this.http.post<ApiResponse<unknown>>(this.url, payload));
  }
}
