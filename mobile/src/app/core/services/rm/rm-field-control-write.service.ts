import { Injectable, Optional } from '@angular/core';
import { OnlineFirstWriteCoordinator } from '../online-first-write.coordinator';
import { AuthService } from '../auth.service';
import { RmFieldControlApiService } from './rm-field-control-api.service';
import { RmFieldControlQueueService } from './rm-field-control-queue.service';
import { RmScopeService } from './rm-scope.service';
import { RmSyncV2BridgeService } from './rm-sync-v2-bridge.service';
import {
  RmFieldControlDto,
  RmFieldControlOp,
  RmFieldControlRequest,
  RmFieldControlResult,
  RmFieldControlStatus
} from './rm-field-control.models';
import { RmOfflinePack } from './rm.models';

const EPSILON = 0.0001;

@Injectable({ providedIn: 'root' })
export class RmFieldControlWriteService {
  constructor(
    private readonly coordinator: OnlineFirstWriteCoordinator,
    private readonly api: RmFieldControlApiService,
    private readonly queue: RmFieldControlQueueService,
    private readonly scope: RmScopeService,
    private readonly auth: AuthService,
    @Optional() private readonly syncV2Bridge?: RmSyncV2BridgeService
  ) {}

  async create(request: RmFieldControlRequest): Promise<RmFieldControlResult> {
    const op = this.buildOp(request);
    if (!this.syncV2Bridge) {
      throw new Error('Le moteur de synchronisation v2 est obligatoire.');
    }

    if (this.syncV2Bridge) {
      const outcome = await this.syncV2Bridge.enqueueAndTryPush<RmFieldControlDto>({
        aggregateType: 'RM_CREDIT_FIELD_CONTROL',
        operation: 'CREATE',
        localId: op.localId,
        forceOffline: request.forceOffline === true,
        payload: {
          creditId: op.creditId,
          reference: op.reference,
          notebookTotalAmount: op.notebookTotalAmount,
          note: op.note,
          observedAt: op.observedAt
        }
      });
      if (outcome.status !== 'v2_unavailable') {
        const dto = outcome.serverPayload;
        const isOnline = outcome.status === 'online';
        const saved: RmFieldControlOp = isOnline && dto
          ? {
              ...op,
              systemTotalAmountPaid: dto.systemTotalAmountPaid ?? op.systemTotalAmountPaid,
              differenceAmount: dto.differenceAmount ?? op.differenceAmount,
              status: (dto.status as RmFieldControlStatus) || op.status,
              isSync: true,
              lastError: null
            }
          : { ...op, isSync: isOnline, lastError: null };
        await this.queue.upsert(saved);
        await this.applyPackMutation(
          saved,
          isOnline && dto
            ? { ecartDecisionStatus: dto.ecartDecisionStatus, modifiable: dto.modifiable }
            : undefined
        );
        return { op: saved, mode: outcome.status };
      }
    }

    const result = await this.coordinator.executeWrite({
      entityLabel: `RmFieldControl:${op.creditId}`,
      forceOffline: request.forceOffline === true,
      saveOnline: async () => {
        const dto = await this.api.create(op.creditId, {
          reference: op.reference,
          notebookTotalAmount: op.notebookTotalAmount,
          note: op.note,
          observedAt: op.observedAt
        });
        const synced: RmFieldControlOp = {
          ...op,
          systemTotalAmountPaid: dto.systemTotalAmountPaid ?? op.systemTotalAmountPaid,
          differenceAmount: dto.differenceAmount ?? op.differenceAmount,
          status: (dto.status as RmFieldControlStatus) || op.status,
          isSync: true,
          lastError: null
        };
        await this.queue.upsert(synced);
        await this.applyPackMutation(synced, {
          ecartDecisionStatus: dto.ecartDecisionStatus,
          modifiable: dto.modifiable
        });
        return synced;
      },
      saveOffline: async () => {
        const pending: RmFieldControlOp = { ...op, isSync: false };
        await this.queue.upsert(pending);
        await this.applyPackMutation(pending);
        return pending;
      }
    });

    return { op: result.data, mode: result.mode };
  }

  private buildOp(request: RmFieldControlRequest): RmFieldControlOp {
    const username = this.auth.currentUser?.username || 'rm';
    const datePart = new Date().toISOString().slice(0, 10).replace(/-/g, '');
    const rand = Math.random().toString(36).slice(2, 8).toUpperCase();
    const system = request.systemTotalAmountPaid || 0;
    const notebook = request.notebookTotalAmount || 0;
    const difference = notebook - system;
    const status: RmFieldControlStatus = Math.abs(difference) < EPSILON ? 'CONFORME' : 'ECART';

    return {
      localId: `fc-${Date.now()}-${rand}`,
      reference: `CFC-${datePart}-${username}-${request.creditId}-${rand}`.slice(0, 64),
      creditId: request.creditId,
      notebookTotalAmount: notebook,
      systemTotalAmountPaid: system,
      differenceAmount: difference,
      status,
      note: request.note?.trim() || undefined,
      clientName: request.clientName,
      creditReference: request.creditReference,
      observedAt: new Date().toISOString(),
      createdAt: new Date().toISOString(),
      isSync: false,
      lastError: null
    };
  }

  private async applyPackMutation(
    op: RmFieldControlOp,
    decision?: { ecartDecisionStatus?: string | null; modifiable?: boolean }
  ): Promise<void> {
    const pack = this.scope.getPack();
    if (!pack) {
      return;
    }

    const todayControls = Array.isArray(pack.creditFieldControlsToday)
      ? [...pack.creditFieldControlsToday]
      : [];
    const entry = {
      creditId: op.creditId,
      reference: op.reference,
      notebookTotalAmount: op.notebookTotalAmount,
      systemTotalAmountPaid: op.systemTotalAmountPaid,
      differenceAmount: op.differenceAmount,
      status: op.status,
      note: op.note,
      observedAt: op.observedAt,
      ecartDecisionStatus: decision
        ? (decision.ecartDecisionStatus ?? null)
        : (op.status === 'ECART' ? 'PENDING' : null),
      modifiable: decision ? decision.modifiable === true : op.status === 'ECART'
    };
    const idx = todayControls.findIndex((c: any) => c?.creditId === op.creditId || c?.reference === op.reference);
    if (idx >= 0) {
      todayControls[idx] = entry;
    } else {
      todayControls.unshift(entry);
    }

    const nextPack: RmOfflinePack = {
      ...pack,
      creditFieldControlsToday: todayControls
    };
    await this.scope.setPack(nextPack);
  }
}
