import { toPushDeliveryItem } from '../utils/tontine-delivery-item-quantity.util';
import { Injectable, Optional } from '@angular/core';
import { TontineMemberRepository } from '../repositories/tontine-member.repository';
import { TontineCollectionRepository } from '../repositories/tontine-collection.repository';
import { TontineDeliveryRepository } from '../repositories/tontine-delivery.repository';
import { TontineStockRepository } from '../repositories/tontine-stock.repository';
import { TontineMemberSyncService } from './sync/tontine-member-sync.service';
import { TontineCollectionSyncService } from './sync/tontine-collection-sync.service';
import { TontineDeliverySyncService } from './sync/tontine-delivery-sync.service';
import { OnlineFirstWriteCoordinator } from './online-first-write.coordinator';
import { TontineCalculationService, hasStaleCollectionHistory } from './tontine-calculation.service';
import { TontineService } from './tontine.service';
import { DatabaseService } from './database.service';
import { TontineCollection, TontineDelivery, TontineDeliveryItem, TontineMember } from '../../models/tontine.model';
import { toContributionMonth } from './tontine-allocation.mapper';
import { resolveMemberDeliveryStatus } from '../utils/tontine-delivery-status.util';
import { firstValueFrom } from 'rxjs';
import { LoggerService } from './logger.service';
import { tontineLog, tontineLogError } from '../utils/tontine-flow-log';
import { SyncEngineService } from '../sync-v2/sync-engine.service';
import { requireSyncEngine } from '../sync-v2/require-sync-engine';
import { FieldOperationGuardService } from './field-operation-guard.service';

export interface CreateTontineDeliveryParams {
  delivery: TontineDelivery;
  items: TontineDeliveryItem[];
  stockUpdates: Array<{ stockId: string; quantity: number }>;
  member: TontineMember;
}

export interface MarkTontineDeliveryDeliveredParams {
  delivery: TontineDelivery;
  member: TontineMember;
  stockUpdates: Array<{ stockId: string; quantity: number }>;
  deliveryDate?: string;
}

import { choicesForPush, MemberPack, parseMemberPacks } from '../../features/tontine/member-packs';

@Injectable({
  providedIn: 'root'
})
export class TontineWriteService {
  constructor(
    private readonly memberRepository: TontineMemberRepository,
    private readonly collectionRepository: TontineCollectionRepository,
    private readonly deliveryRepository: TontineDeliveryRepository,
    private readonly stockRepository: TontineStockRepository,
    private readonly memberSyncService: TontineMemberSyncService,
    private readonly collectionSyncService: TontineCollectionSyncService,
    private readonly deliverySyncService: TontineDeliverySyncService,
    private readonly onlineFirstWriteCoordinator: OnlineFirstWriteCoordinator,
    private readonly calculationService: TontineCalculationService,
    private readonly tontineService: TontineService,
    private readonly databaseService: DatabaseService,
    private readonly logger: LoggerService,
    private readonly syncEngine: SyncEngineService,
    private readonly fieldGuard: FieldOperationGuardService
  ) {}

  async registerMember(member: TontineMember, forceOffline = false): Promise<TontineMember> {
    const engine = requireSyncEngine(this.syncEngine);
    if (member.clientId) {
      await this.fieldGuard.assertClientWritable(member.clientId, 'TONTINE');
    }
    {
      const localMember = await this.persistMember(member, false, false);
      const outcome = await engine.enqueueAfterLocalWrite({
        mutation: {
          commercialUsername: localMember.commercialUsername || '',
          aggregateType: 'TONTINE_MEMBER',
          aggregateUid: localMember.id,
          operation: 'CREATE',
          dependsOnUid: localMember.clientId,
          operationConsentCode: localMember.operationConsentCode ?? null,
          payload: {
            clientUid: localMember.clientId,
            tontineSessionUid: localMember.tontineSessionId,
            frequency: localMember.frequency,
            amount: localMember.amount,
            membershipFeeAmount: localMember.membershipFeeAmount ?? 0,
            membershipFeeConfirmed: localMember.membershipFeeConfirmed ?? false,
            notes: localMember.notes,
            operationConsentCode: localMember.operationConsentCode,
            tontinePackId: localMember.tontinePackId ?? null,
            tontinePackUids: parseMemberPacks(localMember).map((pack) => pack.packUid),
            packChoices: choicesForPush(parseMemberPacks(localMember))
          }
        },
        localResult: localMember,
        forceOffline
      });
      return outcome.mode === 'online'
        ? { ...outcome.data, isLocal: false, isSync: true }
        : outcome.data;
    }
  }

  async updateMember(member: TontineMember, forceOffline = false): Promise<TontineMember> {
    const engine = requireSyncEngine(this.syncEngine);
    {
      const localMember = await this.persistMember(member, false, true);
      const outcome = await engine.enqueueAfterLocalWrite({
        mutation: {
          commercialUsername: localMember.commercialUsername || '',
          aggregateType: 'TONTINE_MEMBER',
          aggregateUid: localMember.id,
          operation: 'UPDATE',
          operationConsentCode: localMember.operationConsentCode ?? null,
          payload: {
            clientUid: localMember.clientId,
            tontineSessionUid: localMember.tontineSessionId,
            frequency: localMember.frequency,
            amount: localMember.amount,
            notes: localMember.notes,
            updateScope: localMember.updateScope,
            operationConsentCode: localMember.operationConsentCode
          }
        },
        localResult: localMember,
        forceOffline
      });
      return outcome.data;
    }
  }

  /** Articles choisis avant commande : enregistrés sur le téléphone puis envoyés, hors ligne compris. */
  async updatePackChoices(member: TontineMember, packs: MemberPack[], packUid: string): Promise<TontineMember> {
    const engine = requireSyncEngine(this.syncEngine);
    const localMember: TontineMember = { ...member, packsJson: JSON.stringify(packs) };
    await this.databaseService.execute('UPDATE tontine_members SET packsJson = ? WHERE id = ?',
      [localMember.packsJson, localMember.id]);
    await engine.enqueueAfterLocalWrite({
      mutation: {
        commercialUsername: localMember.commercialUsername || '',
        aggregateType: 'TONTINE_MEMBER',
        aggregateUid: localMember.id,
        operation: 'UPDATE',
        operationConsentCode: localMember.operationConsentCode ?? null,
        payload: {
          packChoicesOnly: true,
          packChoices: choicesForPush(packs.filter((pack) => pack.packUid === packUid))
        }
      },
      localResult: localMember
    });
    return localMember;
  }

  async recordCollection(
    collection: TontineCollection,
    forceOffline = false,
    coveredPackUids: string[] = []
  ): Promise<TontineCollection> {
    const engine = requireSyncEngine(this.syncEngine);
    if (collection.tontineMemberId) {
      const member = await this.memberRepository.findById(collection.tontineMemberId);
      if (member?.clientId) {
        await this.fieldGuard.assertClientWritable(member.clientId, 'TONTINE');
      }
    }
    {
      const localCol = await this.persistCollection(collection, false);
      const outcome = await engine.enqueueAfterLocalWrite({
        mutation: {
          commercialUsername: localCol.commercialUsername || '',
          aggregateType: 'TONTINE_COLLECTION',
          aggregateUid: localCol.id,
          operation: 'CREATE',
          dependsOnUid: localCol.tontineMemberId,
          operationConsentCode: localCol.operationConsentCode ?? null,
          payload: {
            tontineMemberUid: localCol.tontineMemberId,
            coveredPackUids,
            amount: localCol.amount,
            isDeliveryCollection: localCol.isDeliveryCollection ?? false,
            deliveryReference: localCol.deliveryClientReference ?? null,
            reference: localCol.id,
            notes: localCol.notes,
            operationConsentCode: localCol.operationConsentCode,
            confirmedAmount: localCol.confirmedAmount,
            collectionDate: localCol.collectionDate,
            cotisationDate: localCol.cotisationDate ?? null,
            receivedOn: localCol.receivedOn ?? null,
            operationDate: localCol.collectionDate,
            advanceToNextMonth: localCol.advanceToNextMonth ?? false
          }
        },
        localResult: localCol,
        forceOffline
      });
      return outcome.mode === 'online'
        ? { ...outcome.data, isLocal: false, isSync: true }
        : outcome.data;
    }
  }

  async createDelivery(params: CreateTontineDeliveryParams, forceOffline = false): Promise<TontineDelivery> {
    const engine = requireSyncEngine(this.syncEngine);
    if (params.member?.clientId) {
      await this.fieldGuard.assertClientWritable(params.member.clientId, 'TONTINE');
    }
    const kind = params.delivery.status === 'DELIVERED' ? 'livraison directe' : 'commande';
    const startedAt = Date.now();
    tontineLog(this.logger, `${kind} : enregistrement`, {
      deliveryId: params.delivery.id,
      memberId: params.delivery.tontineMemberId,
      items: params.items.length,
      total: params.delivery.totalAmount,
      forceOffline
    });
    try {
      {
        const localDelivery = await this.persistDelivery(params, false);
        const outcome = await engine.enqueueAfterLocalWrite({
          mutation: {
            commercialUsername: localDelivery.commercialUsername || '',
            aggregateType: 'TONTINE_DELIVERY',
            aggregateUid: localDelivery.id,
            operation: localDelivery.status === 'DELIVERED' ? 'CREATE_AND_DELIVER' : 'CREATE',
            dependsOnUid: localDelivery.tontineMemberId,
            operationConsentCode: localDelivery.operationConsentCode ?? null,
            payload: {
              tontineMemberUid: localDelivery.tontineMemberId,
              reference: localDelivery.reference ?? localDelivery.id,
              authenticityCode: localDelivery.authenticityCode,
              requestDate: localDelivery.requestDate,
              plannedDeliveryDate: localDelivery.plannedDeliveryDate,
              status: localDelivery.status,
              operationConsentCode: localDelivery.operationConsentCode,
              items: params.items.map(toPushDeliveryItem)
            }
          },
          localResult: localDelivery,
          forceOffline
        });
        tontineLog(this.logger, `${kind} : enregistrée`, {
          mode: outcome.mode,
          id: outcome.data.id,
          status: outcome.data.status,
          total: outcome.data.totalAmount,
          mergedIntoExisting: outcome.data.mergedIntoExisting === true,
          ms: Date.now() - startedAt
        });
        return outcome.mode === 'online'
          ? { ...outcome.data, isLocal: false, isSync: true }
          : outcome.data;
      }
    } catch (error) {
      tontineLogError(this.logger, `${kind} : échec`, error, { deliveryId: params.delivery.id, ms: Date.now() - startedAt });
      throw error;
    }
  }

  async markDeliveryAsDelivered(
    params: MarkTontineDeliveryDeliveredParams,
    forceOffline = false
  ): Promise<TontineDelivery> {
    const startedAt = Date.now();
    tontineLog(this.logger, 'remise : enregistrement', {
      deliveryId: params.delivery.id,
      memberId: params.delivery.tontineMemberId,
      items: params.delivery.items?.length ?? 0,
      stockUpdates: params.stockUpdates.length,
      alreadySynced: params.delivery.isSync === true || /^\d+$/.test(params.delivery.id),
      forceOffline
    });
    try {
      const engine = requireSyncEngine(this.syncEngine);
      if (params.member?.clientId) {
        await this.fieldGuard.assertClientWritable(params.member.clientId, 'TONTINE');
      }
      {
        const localDelivery = await this.persistMarkDelivered(params, false);
        const outcome = await engine.enqueueAfterLocalWrite({
          mutation: {
            commercialUsername: localDelivery.commercialUsername || '',
            aggregateType: 'TONTINE_DELIVERY',
            aggregateUid: localDelivery.id,
            operation: 'DELIVER',
            dependsOnUid: localDelivery.tontineMemberId,
            payload: {
              tontineMemberUid: localDelivery.tontineMemberId,
              deliveryDate: localDelivery.deliveryDate
            }
          },
          localResult: localDelivery,
          forceOffline
        });
        tontineLog(this.logger, 'remise : enregistrée', {
          mode: outcome.mode,
          id: outcome.data.id,
          needsDeliverSync: outcome.data.needsDeliverSync === true,
          needsItemsSync: outcome.data.needsItemsSync === true,
          ms: Date.now() - startedAt
        });
        return outcome.data;
      }
    } catch (error) {
      tontineLogError(this.logger, 'remise : échec', error, { deliveryId: params.delivery.id, ms: Date.now() - startedAt });
      throw error;
    }
  }

  private async persistMember(
    member: TontineMember,
    online: boolean,
    isUpdate: boolean
  ): Promise<TontineMember> {
    let persisted: TontineMember = { ...member };

    if (online) {
      if (isUpdate) {
        await this.memberSyncService.postUpdateMember(persisted);
        persisted = {
          ...persisted,
          isLocal: false,
          isSync: true,
          syncDate: new Date().toISOString()
        };
        await this.memberRepository.saveAll([persisted]);
        return persisted;
      }

      const response = await this.memberSyncService.postCreateMember(persisted);
      const serverId = response.id.toString();
      persisted = {
        ...persisted,
        id: serverId,
        isLocal: false,
        isSync: true,
        syncDate: new Date().toISOString()
      };
      await this.memberRepository.saveAll([persisted]);
      return persisted;
    }

    if (isUpdate) {
      await this.memberRepository.updateMember(persisted);
      return persisted;
    }

    await this.memberRepository.save(persisted);
    return persisted;
  }

  private async persistCollection(collection: TontineCollection, online: boolean): Promise<TontineCollection> {
    let persisted: TontineCollection = {
      ...collection,
      advanceToNextMonth: collection.advanceToNextMonth === true,
      contributionMonth: collection.contributionMonth || toContributionMonth(null, collection.collectionDate)
    };

    if (online) {
      const response = await this.collectionSyncService.postCreateCollection(persisted);
      const serverId = response.id.toString();
      const localId = persisted.id;
      persisted = {
        ...persisted,
        id: serverId,
        isLocal: false,
        isSync: true,
        syncDate: new Date().toISOString(),
        societyShareAmount: response.societyShareAmount ?? persisted.societyShareAmount ?? 0,
        contributionMonth: response.contributionMonth || persisted.contributionMonth,
        advanceToNextMonth: response.advanceToNextMonth === true
      };
    }

    await this.collectionRepository.save(persisted);

    if (online && /^\d+$/.test(persisted.tontineMemberId)) {
      await firstValueFrom(this.tontineService.refreshMemberAfterCollection(persisted.tontineMemberId));
    } else {
      await this.replayLocalAllocation(persisted.tontineMemberId, persisted.amount || 0);
    }

    return persisted;
  }

  private async replayLocalAllocation(memberId: string, addedAmount = 0): Promise<void> {
    const member = await this.memberRepository.findById(memberId);
    // Le solde se calcule avec les dates de la session du membre, qui n'est pas forcément l'annuelle.
    const session = member
      ? (await this.databaseService.listTontineSessions())
        .find(s => String(s.id) === String(member.tontineSessionId))
        ?? await this.databaseService.getTontineSession()
      : null;
    if (!member || !session) {
      return;
    }
    const collections = await this.collectionRepository.getByMemberId(memberId);
    // L'historique local peut être partiel (synchro incomplète) : le recalculer écraserait le solde connu du serveur.
    // Dans ce cas, seule la nouvelle cotisation est ajoutée au solde disponible.
    const localSum = collections.reduce((sum, c) => sum + (c.amount || 0), 0);
    if (localSum + 0.5 < (member.totalContribution || 0)) {
      await this.memberRepository.updateDerivedAllocation(memberId, {
        totalContribution: member.totalContribution || 0,
        societyShare: member.societyShare ?? 0,
        availableContribution: (member.availableContribution ?? 0) + addedAmount,
        validatedMonths: member.validatedMonths ?? 0,
        currentMonthDays: member.currentMonthDays ?? 0
      });
      return;
    }
    // Le cache garde des collectes annulées par le serveur (écart de carnet accepté) : le recalcul
    // gonflerait le solde. Le solde du serveur fait foi, seule la nouvelle cotisation s'y ajoute.
    const totalWithAdded = (member.totalContribution || 0) + addedAmount;
    if (hasStaleCollectionHistory({ ...member, totalContribution: totalWithAdded }, collections)) {
      await this.memberRepository.updateDerivedAllocation(memberId, {
        totalContribution: totalWithAdded,
        societyShare: member.societyShare ?? 0,
        availableContribution: (member.availableContribution ?? 0) + addedAmount,
        validatedMonths: member.validatedMonths ?? 0,
        currentMonthDays: member.currentMonthDays ?? 0
      });
      return;
    }
    try {
      const status = await this.calculationService.calculateMemberStatus(member, session, collections);
      await this.memberRepository.updateDerivedAllocation(memberId, {
        totalContribution: status.totalCollected,
        societyShare: status.societyShare,
        availableContribution: status.availableBudget,
        validatedMonths: status.validatedMonths,
        currentMonthDays: status.currentMonthDays
      });
      if (status.collections.length) {
        await this.collectionRepository.saveAll(status.collections, false);
      }
    } catch (error) {
      console.warn('TontineWriteService: local allocation replay failed', error);
    }
  }

  private async persistDelivery(
    params: CreateTontineDeliveryParams,
    online: boolean
  ): Promise<TontineDelivery> {
    const { delivery, items, stockUpdates, member } = params;
    const isDirectDelivery = delivery.status === 'DELIVERED';
    let persistedDelivery: TontineDelivery = {
      ...delivery,
      items: [...items],
      needsDeliverSync: false,
      deliveryDate: isDirectDelivery
        ? (delivery.deliveryDate || new Date().toISOString())
        : (delivery.deliveryDate || delivery.requestDate)
    };

    if (online) {
      tontineLog(this.logger, 'commande : envoi au serveur', { deliveryId: delivery.id, direct: isDirectDelivery });
      const response = await this.deliverySyncService.postCreateDelivery(persistedDelivery, items);
      tontineLog(this.logger, 'commande : réponse du serveur', {
        deliveryId: delivery.id,
        serverId: response.id,
        status: response.deliveryStatus || response.status,
        total: response.totalAmount,
        mergedIntoExisting: response.mergedIntoExisting === true
      });
      if (response.mergedIntoExisting) {
        // Commande déjà saisie sur un autre téléphone : le serveur y a ajouté ces articles.
        const merged = await this.deliverySyncService.applyMergedOrder(persistedDelivery, response);
        await this.memberRepository.saveAll([{
          ...member,
          deliveryStatus: resolveMemberDeliveryStatus(merged.status)
        }]);
        return merged;
      }
      const serverId = response.id.toString();
      const localId = persistedDelivery.id;
      const serverStatus = (response.deliveryStatus || response.status || delivery.status) as TontineDelivery['status'];
      persistedDelivery = {
        ...persistedDelivery,
        id: serverId,
        status: serverStatus === 'VALIDATED' ? 'VALIDATED' : delivery.status,
        isLocal: false,
        isSync: true,
        needsDeliverSync: false,
        syncDate: new Date().toISOString(),
        deliveryDate: response.deliveryDate || persistedDelivery.deliveryDate,
        reference: response.reference || persistedDelivery.reference,
        authenticityCode: response.authenticityCode || persistedDelivery.authenticityCode,
        items: items.map((item) => ({
          ...item,
          tontineDeliveryId: serverId,
          id: `tdi-${serverId}-${item.articleId}`
        }))
      };
    }

    await this.deliveryRepository.saveAll([persistedDelivery]);
    tontineLog(this.logger, 'commande : écrite dans la base du téléphone', {
      deliveryId: persistedDelivery.id,
      status: persistedDelivery.status,
      isSync: persistedDelivery.isSync === true,
      isLocal: persistedDelivery.isLocal === true
    });

    if (isDirectDelivery) {
      for (const update of stockUpdates) {
        await this.stockRepository.updateQuantities(update.stockId, update.quantity);
      }
    }

    const updatedMember: TontineMember = {
      ...member,
      deliveryStatus: resolveMemberDeliveryStatus(persistedDelivery.status)
    };
    await this.memberRepository.saveAll([updatedMember]);

    return persistedDelivery;
  }

  private async persistMarkDelivered(
    params: MarkTontineDeliveryDeliveredParams,
    online: boolean
  ): Promise<TontineDelivery> {
    const { delivery, member, stockUpdates } = params;
    const deliveryDate = params.deliveryDate || new Date().toISOString();
    const alreadySynced = delivery.isSync === true || /^\d+$/.test(delivery.id);
    // Le drapeau peut manquer sur un objet venu du store : il est relu en base pour ne pas être effacé par saveAll.
    const itemsPending = await this.hasPendingItems(delivery);
    let persisted: TontineDelivery = {
      ...delivery,
      needsItemsSync: itemsPending,
      status: 'DELIVERED',
      deliveryDate,
      needsDeliverSync: !online && alreadySynced,
      isSync: online ? true : (alreadySynced ? delivery.isSync : false),
      isLocal: online ? false : delivery.isLocal
    };

    if (online) {
      if (alreadySynced) {
        const serverId = /^\d+$/.test(delivery.id)
          ? delivery.id
          : await this.deliveryRepository.getServerId(delivery.id, 'tontine-delivery');
        if (!serverId) {
          throw new Error(`Impossible de trouver l'ID serveur pour marquer la livraison ${delivery.id}`);
        }
        // Articles modifiés hors ligne : ils partent avant la remise, sinon la commande serait livrée à l'ancien contenu.
        const itemsFlushed = await this.flushPendingItems(delivery, serverId);
        const response = await this.deliverySyncService.postMarkDelivered(serverId);
        persisted = {
          ...persisted,
          id: serverId,
          ...(itemsFlushed ? { needsItemsSync: false } : {}),
          deliveryDate: response.deliveryDate || deliveryDate,
          needsDeliverSync: false,
          isSync: true,
          isLocal: false,
          syncDate: new Date().toISOString()
        };
        // Identité v2 : sync_uid inchangé, serverId posé sur la ligne.
      } else {
        const response = await this.deliverySyncService.postCreateDelivery(
          { ...persisted, status: 'DELIVERED' },
          delivery.items || await this.deliveryRepository.getItems(delivery.id)
        );
        const serverId = response.id.toString();
        persisted = {
          ...persisted,
          id: serverId,
          needsDeliverSync: false,
          isSync: true,
          isLocal: false,
          syncDate: new Date().toISOString(),
          deliveryDate: response.deliveryDate || deliveryDate,
          reference: response.reference || persisted.reference,
          authenticityCode: response.authenticityCode || persisted.authenticityCode,
          items: (delivery.items || []).map((item) => ({
            ...item,
            tontineDeliveryId: serverId,
            id: `tdi-${serverId}-${item.articleId}`
          }))
        };
      }
    }

    await this.deliveryRepository.saveAll([persisted]);
    if (persisted.id !== delivery.id) {
      // La livraison est enregistrée sous l'ID serveur : retirer la ligne locale restée en PENDING.
      await this.deliveryRepository.deleteLocalTwin(delivery.id);
    }
    if (alreadySynced && !online) {
      await this.deliveryRepository.updateDeliveryStatusFields(persisted.id, {
        status: 'DELIVERED',
        deliveryDate,
        needsDeliverSync: true,
        isSync: true,
        isLocal: false
      });
    }

    for (const update of stockUpdates) {
      await this.stockRepository.updateQuantities(update.stockId, update.quantity);
    }

    const updatedMember: TontineMember = {
      ...member,
      deliveryStatus: 'DELIVERED'
    };
    await this.memberRepository.saveAll([updatedMember]);

    return persisted;
  }

  /**
   * Met à jour les articles d'une commande (et, si demandé, sa date de livraison prévue).
   * Le serveur refuse si le total dépasse le prévisionnel ; le solde réel n'est contrôlé qu'à la remise.
   * Hors ligne, la modification est écrite dans SQLite et envoyée à la synchronisation.
   */
  async replaceDeliveryItems(
    delivery: TontineDelivery,
    items: TontineDeliveryItem[],
    options?: { plannedDeliveryDate: string | null }
  ): Promise<number> {
    return (await this.replaceDeliveryItemsWithMode(delivery, items, options)).total;
  }

  /** Comme {@link replaceDeliveryItems}, en indiquant si la modification attend encore sa synchronisation. */
  async replaceDeliveryItemsWithMode(
    delivery: TontineDelivery,
    items: TontineDeliveryItem[],
    options?: { plannedDeliveryDate: string | null },
    forceOffline = false
  ): Promise<{ total: number; savedOffline: boolean }> {
    const kept = items
      .filter(item => item.quantity > 0)
      .map(item => ({ ...item, tontineDeliveryId: delivery.id }));
    if (kept.length === 0) {
      throw new Error('La commande doit contenir au moins un article.');
    }
    const localTotal = kept.reduce((sum, item) => sum + (item.totalPrice || 0), 0);
    const planned = options ? { plannedDeliveryDate: options.plannedDeliveryDate } : undefined;
    const serverId = await this.resolveServerDeliveryId(delivery);
    tontineLog(this.logger, 'modification des articles', {
      deliveryId: delivery.id,
      serverId,
      items: kept.length,
      total: localTotal,
      datePrevueModifiee: options !== undefined,
      forceOffline
    });

    if (!serverId) {
      // Commande saisie hors ligne et pas encore envoyée : la synchro enverra directement ces articles.
      await this.deliveryRepository.replaceItems(delivery.id, kept, localTotal, planned);
      tontineLog(this.logger, 'modification des articles : commande locale non synchronisée, modifiée en base', {
        deliveryId: delivery.id
      });
      return { total: localTotal, savedOffline: true };
    }

    const engine = requireSyncEngine(this.syncEngine);
    await this.deliveryRepository.replaceItems(delivery.id, kept, localTotal, planned);
    const outcome = await engine.enqueueAfterLocalWrite({
      mutation: {
        commercialUsername: delivery.commercialUsername || '',
        aggregateType: 'TONTINE_DELIVERY',
        aggregateUid: delivery.id,
        operation: 'REPLACE_ITEMS',
        dependsOnUid: delivery.tontineMemberId,
        payload: {
          items: kept.map(toPushDeliveryItem),
          plannedDeliveryDate: planned?.plannedDeliveryDate ?? delivery.plannedDeliveryDate ?? null
        }
      },
      localResult: localTotal,
      forceOffline
    });
    tontineLog(this.logger, 'modification des articles : enregistrée', {
      deliveryId: delivery.id,
      mode: outcome.mode,
      total: outcome.data
    });
    return { total: outcome.data, savedOffline: outcome.mode === 'offline' };
  }

  /** Envoie les articles modifiés hors ligne, avant une remise en ligne. Renvoie true s'ils sont partis. */
  private async flushPendingItems(delivery: TontineDelivery, serverId: string): Promise<boolean> {
    if (!(await this.hasPendingItems(delivery))) {
      return false;
    }
    const stored = await this.deliveryRepository.findById(delivery.id);
    const items = await this.deliveryRepository.getItems(delivery.id);
    const engine = requireSyncEngine(this.syncEngine);
    await engine.enqueueAfterLocalWrite({
      mutation: {
        commercialUsername: delivery.commercialUsername || stored?.commercialUsername || '',
        aggregateType: 'TONTINE_DELIVERY',
        aggregateUid: delivery.id,
        operation: 'REPLACE_ITEMS',
        dependsOnUid: delivery.tontineMemberId,
        payload: {
          items: items.map(toPushDeliveryItem),
          plannedDeliveryDate: delivery.plannedDeliveryDate ?? stored?.plannedDeliveryDate ?? null
        }
      },
      localResult: true,
      forceOffline: false
    });
    await this.deliveryRepository.markItemsSynced(delivery.id);
    return true;
  }

  private async hasPendingItems(delivery: TontineDelivery): Promise<boolean> {
    if (delivery.needsItemsSync === true) {
      return true;
    }
    const stored = await this.deliveryRepository.findById(delivery.id) as { needsItemsSync?: unknown } | null;
    return stored?.needsItemsSync === true || stored?.needsItemsSync === 1;
  }

  /**
   * Demandes de stock que la modification de cette commande annulerait ou allégerait, en une phrase.
   * Vide si la commande n'est pas encore sur le serveur ou si rien n'est touché.
   */
  async stockRequestImpactMessage(delivery: TontineDelivery): Promise<string> {
    const serverId = await this.resolveServerDeliveryId(delivery);
    return serverId ? this.deliverySyncService.getStockRequestImpactMessage(serverId) : '';
  }

  private async resolveServerDeliveryId(delivery: TontineDelivery): Promise<string | null> {
    if (/^\d+$/.test(delivery.id)) {
      return delivery.id;
    }
    return this.deliveryRepository.getServerId(delivery.id, 'tontine-delivery');
  }
}
