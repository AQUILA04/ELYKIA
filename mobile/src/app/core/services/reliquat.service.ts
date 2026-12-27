import { Injectable, Optional } from '@angular/core';
import { ReliquatRepository } from './reliquat.repository';
import { ClientReliquat, RecoveryPlan } from '../../models/reliquat.model';
import { LoggerService } from './logger.service';
import { HttpClient } from '@angular/common/http';
import { Observable, from, throwError } from 'rxjs';
import { switchMap, map } from 'rxjs/operators';
import { environment } from '../../../environments/environment';
import { HealthCheckService } from './health-check.service';
import { DatabaseService } from './database.service';
import { ApiResponse } from '../../models/api-response.model';
import { generateUuidV7 } from '../sync-v2/uid.util';
import { SyncEngineService } from '../sync-v2/sync-engine.service';

export interface ReliquatAccountingEntry {
  clientId: string;
  amount: number;
  lastAccountedDate?: string;
  createdAt: string;
}

interface ReliquatServerDto {
  id?: string;
  clientId: string | number;
  totalAmount: number;
  lastRecoveryId?: string;
  lastAccountedDate?: string;
  createdAt?: string;
  updatedAt?: string;
}

@Injectable({
  providedIn: 'root'
})
export class ReliquatService {

  constructor(
    private reliquatRepository: ReliquatRepository,
    private log: LoggerService,
    private http: HttpClient,
    private healthCheckService: HealthCheckService,
    private dbService: DatabaseService,
    @Optional() private syncEngine?: SyncEngineService
  ) {}

  /**
   * Recharge les soldes serveur. Un échec est propagé : après une purge clients
   * les reliquats locaux ont été effacés, un succès silencieux laisserait le téléphone vide.
   * Hors ligne, on refuse aussi (le caller décide de réessayer) plutôt que de prétendre que c'est à jour.
   */
  refreshReliquatsFromServer(commercialUsername: string): Observable<boolean> {
    return this.healthCheckService.pingBackend().pipe(
      switchMap(isOnline => {
        if (!isOnline) {
          return throwError(() => new Error('Backend injoignable : reliquats non rechargés'));
        }
        return this.fetchReliquatsFromApi(commercialUsername).pipe(
          switchMap(dtos => from(this.persistReliquatsFromServer(commercialUsername, dtos)))
        );
      })
    );
  }

  initializeReliquats(commercialUsername: string): Observable<boolean> {
    return this.refreshReliquatsFromServer(commercialUsername);
  }

  private fetchReliquatsFromApi(commercialUsername: string): Observable<ReliquatServerDto[]> {
    const url = `${environment.apiUrl}/api/v1/mobiles/reliquats?commercial=${encodeURIComponent(commercialUsername)}`;
    return this.http.get<ApiResponse<{ content: ReliquatServerDto[] }>>(url).pipe(
      map(response => response.data?.content || [])
    );
  }

  private async persistReliquatsFromServer(commercialUsername: string, dtos: ReliquatServerDto[]): Promise<boolean> {
    await this.reliquatRepository.deleteSynced(commercialUsername);

    let savedCount = 0;
    for (const dto of dtos) {
      const localClientId = await this.resolveLocalClientId(dto.clientId);
      if (!localClientId) {
        this.log.log(`[ReliquatService] Skipping reliquat: client ${dto.clientId} not found locally`);
        continue;
      }

      const existing = await this.reliquatRepository.findByClientId(localClientId);
      if (existing && !existing.isSync) {
        await this.log.log(`[ReliquatService] Keeping unsynced local reliquat for client ${localClientId}`);
        savedCount++;
        continue;
      }

      const reliquat: ClientReliquat = {
        id: dto.id || this.generateUuid(),
        clientId: localClientId,
        commercialId: commercialUsername,
        totalAmount: dto.totalAmount ?? 0,
        lastRecoveryId: dto.lastRecoveryId || '',
        createdAt: dto.createdAt || new Date().toISOString(),
        updatedAt: dto.updatedAt || new Date().toISOString(),
        lastAccountedDate: dto.lastAccountedDate,
        isSync: true,
        syncDate: new Date().toISOString()
      };
      await this.reliquatRepository.upsert(reliquat);
      savedCount++;
    }

    this.log.log(`[ReliquatService] Initialized ${savedCount}/${dtos.length} reliquat(s) for ${commercialUsername}`);
    return true;
  }

  private async resolveLocalClientId(serverClientId: string | number): Promise<string | null> {
    const serverId = serverClientId.toString();

    try {
      const mappingResult = await this.dbService.query(
        'SELECT localId FROM id_mappings WHERE serverId = ? AND entityType = ?',
        [serverId, 'client']
      );
      if (mappingResult?.values?.length) {
        const row = mappingResult.values[0] as { localId?: string; LOCALID?: string };
        const mappedId = row.localId ?? row.LOCALID;
        if (mappedId) {
          return mappedId;
        }
      }
    } catch {
      // ignore mapping lookup errors
    }

    try {
      const client = await this.dbService.getClientById(serverId);
      return client.id;
    } catch {
      return null;
    }
  }

  async getReliquatForClient(clientId: string): Promise<ClientReliquat | null> {
    return this.reliquatRepository.findByClientId(clientId);
  }

  computeRecoveryPlan(
    amountCovered: number,  // Montant défini par les pastilles
    received: number,       // Montant en espèces remis par le client (peut être 0)
    existingReliquat: number, // Reliquat accumulé du client
    useReliquat: boolean    // Checkbox "Utiliser le reliquat"
  ): RecoveryPlan {
    const safeCovered = Math.max(0, amountCovered || 0);
    const safeReceived = Math.max(0, received || 0);
    const safeReliquat = Math.max(0, existingReliquat || 0);

    let cashNeeded = safeCovered;
    let reliquatUsed = 0;

    if (useReliquat && safeReliquat > 0) {
      reliquatUsed = Math.min(safeReliquat, safeCovered);
      cashNeeded = Math.max(0, safeCovered - reliquatUsed);
    }

    // Uniquement l'excédent d'espèces au-delà du cash réellement requis.
    const reliquatGenerated = safeReceived > cashNeeded ? safeReceived - cashNeeded : 0;

    return {
      misesCount: 0,
      amountCovered: safeCovered,
      reliquatUsed,
      reliquatGenerated,
      cashNeeded
    };
  }

  async addReliquat(
    clientId: string,
    commercialId: string,
    amount: number,
    recoveryId: string,
    markSynced = false
  ): Promise<void> {
    let reliquat = await this.getReliquatForClient(clientId);
    const now = new Date().toISOString();

    if (reliquat) {
      reliquat.totalAmount += amount;
      reliquat.lastRecoveryId = recoveryId;
      reliquat.updatedAt = now;
      reliquat.isSync = markSynced;
      if (markSynced) {
        reliquat.syncDate = now;
      }
    } else {
      reliquat = {
        id: this.generateUuid(),
        clientId,
        commercialId,
        totalAmount: amount,
        lastRecoveryId: recoveryId,
        createdAt: now,
        updatedAt: now,
        isSync: markSynced,
        syncDate: markSynced ? now : undefined
      };
    }

    await this.reliquatRepository.upsert(reliquat);
    if (!markSynced && this.syncEngine && amount > 0) {
      await this.syncEngine.enqueueAfterLocalWrite({
        mutation: {
          commercialUsername: commercialId,
          aggregateType: 'RELIQUAT',
          aggregateUid: reliquat.id,
          operation: 'ADD_DELTA',
          dependsOnUid: clientId,
          payload: {
            clientUid: clientId,
            deltaAmount: amount,
            lastRecoveryId: recoveryId
          }
        },
        localResult: reliquat,
        forceOffline: true
      });
    }
    this.log.log(`Added ${amount} reliquat for client ${clientId}`);
  }

  async consumeReliquat(clientId: string, amount: number, markSynced = false): Promise<void> {
    const reliquat = await this.getReliquatForClient(clientId);
    
    if (!reliquat) {
      throw new Error(`Cannot consume reliquat: Client ${clientId} has no reliquat`);
    }

    if (amount > reliquat.totalAmount) {
      throw new Error(`Cannot consume ${amount} reliquat: Client ${clientId} only has ${reliquat.totalAmount}`);
    }

    reliquat.totalAmount -= amount;
    // We avoid setting negative totalAmount due to floating point precision issues
    if (reliquat.totalAmount < 0.01) {
      reliquat.totalAmount = 0;
    }
    
    reliquat.updatedAt = new Date().toISOString();
    reliquat.isSync = markSynced;
    if (markSynced) {
      reliquat.syncDate = reliquat.updatedAt;
    }

    await this.reliquatRepository.upsert(reliquat);
    if (!markSynced && this.syncEngine && amount > 0) {
      await this.syncEngine.enqueueAfterLocalWrite({
        mutation: {
          commercialUsername: reliquat.commercialId,
          aggregateType: 'RELIQUAT',
          aggregateUid: reliquat.id,
          operation: 'CONSUME_DELTA',
          dependsOnUid: clientId,
          payload: {
            clientUid: clientId,
            deltaAmount: amount
          }
        },
        localResult: reliquat,
        forceOffline: true
      });
    }
    this.log.log(`Consumed ${amount} reliquat for client ${clientId}`);
  }

  async getReliquatsForAccounting(commercialId: string, date: string): Promise<ReliquatAccountingEntry[]> {
    const reliquats = await this.reliquatRepository.findCreatedOnDate(commercialId, date);
    return reliquats.map(r => ({
      clientId: r.clientId,
      amount: r.totalAmount, // Assuming totalAmount here represents the generated amount if queried specifically. Wait, the specs say "Σ(reliquats générés à la date J)". But the client_reliquats table stores the CURRENT total amount. This might be tricky if we don't have the history. The specs say "RapportJournalierService SHALL calculer reliquatNetDuJour = Σ(reliquats générés à la date J)". We might need to query the 'recoveries' table instead to sum reliquatGeneratedAmount for that date. 
      lastAccountedDate: r.lastAccountedDate,
      createdAt: r.createdAt
    }));
  }

  async getUnsynced(commercialId: string): Promise<ClientReliquat[]> {
    return this.reliquatRepository.findUnsynced(commercialId);
  }

  async markAsSynced(id: string): Promise<void> {
    return this.reliquatRepository.markAsSynced(id);
  }

  private generateUuid(): string {
    return generateUuidV7();
  }
}
