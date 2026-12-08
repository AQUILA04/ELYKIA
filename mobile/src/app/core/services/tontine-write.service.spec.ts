import { TestBed } from '@angular/core/testing';
import { LoggerService } from './logger.service';
import { TontineWriteService } from './tontine-write.service';
import { TontineMemberRepository } from '../repositories/tontine-member.repository';
import { TontineCollectionRepository } from '../repositories/tontine-collection.repository';
import { TontineDeliveryRepository } from '../repositories/tontine-delivery.repository';
import { TontineStockRepository } from '../repositories/tontine-stock.repository';
import { TontineMemberSyncService } from './sync/tontine-member-sync.service';
import { TontineCollectionSyncService } from './sync/tontine-collection-sync.service';
import { TontineDeliverySyncService } from './sync/tontine-delivery-sync.service';
import { OnlineFirstWriteCoordinator } from './online-first-write.coordinator';
import { TontineCalculationService } from './tontine-calculation.service';
import { TontineService } from './tontine.service';
import { DatabaseService } from './database.service';
import { of } from 'rxjs';

describe('TontineWriteService', () => {
  let service: TontineWriteService;
  let coordinator: jasmine.SpyObj<OnlineFirstWriteCoordinator>;
  let collectionSyncService: { postCreateCollection: jasmine.Spy };
  let collectionRepository: {
    save: jasmine.Spy;
    saveAll: jasmine.Spy;
    saveIdMapping: jasmine.Spy;
    getByMemberId: jasmine.Spy;
  };

  beforeEach(() => {
    coordinator = jasmine.createSpyObj('OnlineFirstWriteCoordinator', ['executeWrite']);
    coordinator.executeWrite.and.callFake(async (options) => ({
      data: await options.saveOffline(),
      mode: 'offline' as const
    }));
    collectionSyncService = {
      postCreateCollection: jasmine.createSpy('postCreateCollection')
    };
    collectionRepository = {
      save: jasmine.createSpy('save').and.resolveTo(),
      saveAll: jasmine.createSpy('saveAll').and.resolveTo(),
      saveIdMapping: jasmine.createSpy('saveIdMapping').and.resolveTo(),
      getByMemberId: jasmine.createSpy('getByMemberId').and.resolveTo([])
    };

    TestBed.configureTestingModule({
      providers: [
        TontineWriteService,
        { provide: TontineMemberRepository, useValue: {
          save: jasmine.createSpy('save'),
          saveAll: jasmine.createSpy('saveAll').and.resolveTo(),
          updateMember: jasmine.createSpy('updateMember'),
          saveIdMapping: jasmine.createSpy('saveIdMapping'),
          findById: jasmine.createSpy('findById').and.resolveTo(null),
          updateDerivedAllocation: jasmine.createSpy('updateDerivedAllocation').and.resolveTo()
        } },
        { provide: TontineCollectionRepository, useValue: collectionRepository },
        { provide: TontineDeliveryRepository, useValue: {
          saveAll: jasmine.createSpy('saveAll').and.resolveTo(),
          saveIdMapping: jasmine.createSpy('saveIdMapping').and.resolveTo(),
          updateDeliveryStatusFields: jasmine.createSpy('updateDeliveryStatusFields').and.resolveTo(),
          getItems: jasmine.createSpy('getItems').and.resolveTo([]),
          getServerId: jasmine.createSpy('getServerId').and.resolveTo(null),
          findById: jasmine.createSpy('findById').and.resolveTo(null),
          replaceItems: jasmine.createSpy('replaceItems').and.resolveTo(),
          markItemsSynced: jasmine.createSpy('markItemsSynced').and.resolveTo(),
          markItemsPending: jasmine.createSpy('markItemsPending').and.resolveTo(),
          deleteLocalTwin: jasmine.createSpy('deleteLocalTwin').and.resolveTo()
        } },
        { provide: TontineStockRepository, useValue: { updateQuantities: jasmine.createSpy('updateQuantities').and.resolveTo() } },
        { provide: TontineMemberSyncService, useValue: {} },
        { provide: TontineCollectionSyncService, useValue: collectionSyncService },
        { provide: TontineDeliverySyncService, useValue: {
          postCreateDelivery: jasmine.createSpy('postCreateDelivery'),
          postMarkDelivered: jasmine.createSpy('postMarkDelivered'),
          postReplaceItems: jasmine.createSpy('postReplaceItems'),
          applyMergedOrder: jasmine.createSpy('applyMergedOrder')
        } },
        { provide: OnlineFirstWriteCoordinator, useValue: coordinator },
        { provide: LoggerService, useValue: { log: jasmine.createSpy('log'), trace: jasmine.createSpy('trace'), error: jasmine.createSpy('error') } },
        { provide: TontineCalculationService, useValue: {
          calculateMemberStatus: jasmine.createSpy('calculateMemberStatus').and.resolveTo({
            totalCollected: 0, societyShare: 0, availableBudget: 0, validatedMonths: 0, currentMonthDays: 0, collections: []
          })
        } },
        { provide: TontineService, useValue: { refreshMemberAfterCollection: () => of(null) } },
        { provide: DatabaseService, useValue: { getTontineSession: jasmine.createSpy('getTontineSession').and.resolveTo(null) } }
      ]
    });

    service = TestBed.inject(TontineWriteService);
  });

  it('delegates member registration to online-first coordinator', async () => {
    const member = { id: 'local-1', clientId: 'c1' } as any;

    await service.registerMember(member);

    expect(coordinator.executeWrite).toHaveBeenCalled();
  });

  it('persists server allocation fields after a successful online-first POST', async () => {
    coordinator.executeWrite.and.callFake(async (options) => ({
      data: await options.saveOnline(),
      mode: 'online' as const
    }));
    collectionSyncService.postCreateCollection.and.resolveTo({
      id: 99,
      amount: 5000,
      collectionDate: '2026-03-15',
      societyShareAmount: 1000,
      contributionMonth: '2026-03-01',
      advanceToNextMonth: false
    });

    const saved = await service.recordCollection({
      id: 'uuid-1',
      tontineMemberId: '42',
      amount: 5000,
      collectionDate: '2026-03-15T08:00:00.000Z',
      isLocal: true,
      isSync: false,
      advanceToNextMonth: false
    } as any);

    expect(saved.id).toBe('99');
    expect(saved.societyShareAmount).toBe(1000);
    expect(saved.contributionMonth).toBe('2026-03-01');
    expect(saved.isSync).toBeTrue();
    expect(collectionRepository.saveIdMapping).toHaveBeenCalledWith('uuid-1', '99', 'tontine-collection');
  });

  it('retries the same UUID reference after a POST timeout by keeping the local id as reference', async () => {
    coordinator.executeWrite.and.callFake(async (options) => ({
      data: await options.saveOnline(),
      mode: 'online' as const
    }));
    collectionSyncService.postCreateCollection.and.resolveTo({
      id: 77,
      amount: 3000,
      collectionDate: '2026-03-15',
      societyShareAmount: 1000,
      contributionMonth: '2026-03-01'
    });

    await service.recordCollection({
      id: 'uuid-retry',
      tontineMemberId: '42',
      amount: 3000,
      collectionDate: '2026-03-15',
      isLocal: true,
      isSync: false
    } as any);

    expect(collectionSyncService.postCreateCollection.calls.mostRecent().args[0].id).toBe('uuid-retry');
  });

  it('adds an offline collection to the server balance when cancelled collections are still cached', async () => {
    const memberRepo = TestBed.inject(TontineMemberRepository) as any;
    const db = TestBed.inject(DatabaseService) as any;
    const calculation = TestBed.inject(TontineCalculationService) as any;
    memberRepo.findById.and.resolveTo({
      id: '42', isLocal: false, isSync: true,
      totalContribution: 60000, societyShare: 5000, availableContribution: 55000,
      validatedMonths: 1, currentMonthDays: 10
    });
    db.getTontineSession.and.resolveTo({ id: 's1', startDate: '2026-02-01', endDate: '2026-11-30', status: 'ACTIVE' });
    collectionRepository.getByMemberId.and.resolveTo([
      { id: '10', amount: 60000, isLocal: false, isSync: true },
      { id: '11', amount: 35200, isLocal: false, isSync: true },
      { id: 'uuid-new', amount: 1000, isLocal: true, isSync: false }
    ]);

    await service.recordCollection({
      id: 'uuid-new',
      tontineMemberId: '42',
      amount: 1000,
      collectionDate: '2026-11-15',
      isLocal: true,
      isSync: false
    } as any);

    expect(calculation.calculateMemberStatus).not.toHaveBeenCalled();
    expect(memberRepo.updateDerivedAllocation).toHaveBeenCalledWith('42', {
      totalContribution: 61000,
      societyShare: 5000,
      availableContribution: 56000,
      validatedMonths: 1,
      currentMonthDays: 10
    });
  });

  it('creates an order without deducting stock and sets member PENDING', async () => {
    const deliveryRepo = TestBed.inject(TontineDeliveryRepository) as any;
    const stockRepo = TestBed.inject(TontineStockRepository) as any;
    const memberRepo = TestBed.inject(TontineMemberRepository) as any;

    const saved = await service.createDelivery({
      delivery: {
        id: 'd1',
        tontineMemberId: 'm1',
        commercialUsername: 'c1',
        requestDate: '2026-09-17T10:00:00.000Z',
        status: 'PENDING',
        totalAmount: 1000,
        isLocal: true,
        isSync: false
      } as any,
      items: [],
      stockUpdates: [{ stockId: 's1', quantity: 2 }],
      member: { id: 'm1', deliveryStatus: 'PENDING' } as any
    });

    expect(saved.status).toBe('PENDING');
    expect(stockRepo.updateQuantities).not.toHaveBeenCalled();
    expect(memberRepo.saveAll).toHaveBeenCalledWith([jasmine.objectContaining({ deliveryStatus: 'PENDING' })]);
  });

  it('creates a direct delivery and deducts stock', async () => {
    const stockRepo = TestBed.inject(TontineStockRepository) as any;
    const memberRepo = TestBed.inject(TontineMemberRepository) as any;

    await service.createDelivery({
      delivery: {
        id: 'd2',
        tontineMemberId: 'm1',
        commercialUsername: 'c1',
        requestDate: '2026-09-17T10:00:00.000Z',
        deliveryDate: '2026-09-17T10:00:00.000Z',
        status: 'DELIVERED',
        totalAmount: 1000,
        isLocal: true,
        isSync: false
      } as any,
      items: [],
      stockUpdates: [{ stockId: 's1', quantity: 2 }],
      member: { id: 'm1', deliveryStatus: 'PENDING' } as any
    });

    expect(stockRepo.updateQuantities).toHaveBeenCalledWith('s1', 2);
    expect(memberRepo.saveAll).toHaveBeenCalledWith([jasmine.objectContaining({ deliveryStatus: 'DELIVERED' })]);
  });

  it('keeps the server order when an online order was merged into one saved on another phone', async () => {
    const deliveryRepo = TestBed.inject(TontineDeliveryRepository) as any;
    const memberRepo = TestBed.inject(TontineMemberRepository) as any;
    const syncService = TestBed.inject(TontineDeliverySyncService) as any;
    coordinator.executeWrite.and.callFake(async (options) => ({
      data: await options.saveOnline(),
      mode: 'online' as const
    }));
    syncService.postCreateDelivery.and.resolveTo({ id: 7001, reference: 'LIV-A', totalAmount: 35000, mergedIntoExisting: true });
    syncService.applyMergedOrder.and.callFake(async (local: any) => ({
      ...local, id: '7001', reference: 'LIV-A', totalAmount: 35000, status: 'PENDING', mergedIntoExisting: true
    }));

    const saved = await service.createDelivery({
      delivery: {
        id: 'local-b', tontineMemberId: 'm1', commercialUsername: 'COM005',
        requestDate: '2026-11-20T10:00:00.000Z', status: 'PENDING', totalAmount: 5000, isLocal: true, isSync: false
      } as any,
      items: [],
      stockUpdates: [],
      member: { id: 'm1', deliveryStatus: 'VALIDATED' } as any
    });

    expect(saved.mergedIntoExisting).toBeTrue();
    expect(saved.id).toBe('7001');
    expect(saved.totalAmount).toBe(35000);
    expect(deliveryRepo.saveAll).not.toHaveBeenCalled();
    expect(memberRepo.saveAll).toHaveBeenCalledWith([jasmine.objectContaining({ deliveryStatus: 'PENDING' })]);
  });

  it('removes the local PENDING row when an unsynced order is delivered online', async () => {
    const deliveryRepo = TestBed.inject(TontineDeliveryRepository) as any;
    const syncService = TestBed.inject(TontineDeliverySyncService) as any;
    coordinator.executeWrite.and.callFake(async (options) => ({
      data: await options.saveOnline(),
      mode: 'online' as const
    }));
    syncService.postCreateDelivery.and.resolveTo({ id: 42, reference: 'TL-1' });

    const saved = await service.markDeliveryAsDelivered({
      delivery: {
        id: 'local-uuid',
        tontineMemberId: 'm1',
        status: 'PENDING',
        isLocal: true,
        isSync: false,
        items: [{ id: 'i1', articleId: 'a1', quantity: 1 }]
      } as any,
      member: { id: 'm1', deliveryStatus: 'PENDING' } as any,
      stockUpdates: []
    });

    expect(saved.id).toBe('42');
    expect(deliveryRepo.saveAll).toHaveBeenCalledWith([jasmine.objectContaining({ id: '42', status: 'DELIVERED' })]);
    expect(deliveryRepo.deleteLocalTwin).toHaveBeenCalledWith('local-uuid');
  });

  it('keeps the row when a synced order is delivered online under the same id', async () => {
    const deliveryRepo = TestBed.inject(TontineDeliveryRepository) as any;
    const syncService = TestBed.inject(TontineDeliverySyncService) as any;
    coordinator.executeWrite.and.callFake(async (options) => ({
      data: await options.saveOnline(),
      mode: 'online' as const
    }));
    syncService.postMarkDelivered.and.resolveTo({ id: 55 });

    await service.markDeliveryAsDelivered({
      delivery: { id: '55', tontineMemberId: 'm1', status: 'PENDING', isSync: true, isLocal: false, items: [] } as any,
      member: { id: 'm1' } as any,
      stockUpdates: []
    });

    expect(deliveryRepo.deleteLocalTwin).not.toHaveBeenCalled();
  });

  it('marks a synced order as delivered offline with needsDeliverSync', async () => {
    const deliveryRepo = TestBed.inject(TontineDeliveryRepository) as any;
    const stockRepo = TestBed.inject(TontineStockRepository) as any;

    const saved = await service.markDeliveryAsDelivered({
      delivery: {
        id: '55',
        tontineMemberId: 'm1',
        status: 'PENDING',
        isSync: true,
        isLocal: false,
        items: []
      } as any,
      member: { id: 'm1' } as any,
      stockUpdates: [{ stockId: 's1', quantity: 1 }]
    });

    expect(saved.status).toBe('DELIVERED');
    expect(saved.needsDeliverSync).toBeTrue();
    expect(deliveryRepo.updateDeliveryStatusFields).toHaveBeenCalled();
    expect(stockRepo.updateQuantities).toHaveBeenCalledWith('s1', 1);
  });

  describe('order items edit', () => {
    const lines = [
      { id: 'i1', tontineDeliveryId: '55', articleId: '7', quantity: 2, unitPrice: 5000, totalPrice: 10000 },
      { id: 'i2', tontineDeliveryId: '55', articleId: '8', quantity: 0, unitPrice: 1000, totalPrice: 0 }
    ] as any[];

    it('edits an order not yet on the server locally, without calling the server', async () => {
      const deliveryRepo = TestBed.inject(TontineDeliveryRepository) as any;
      const syncService = TestBed.inject(TontineDeliverySyncService) as any;

      const result = await service.replaceDeliveryItemsWithMode({ id: 'local-uuid' } as any, lines);

      expect(result).toEqual({ total: 10000, savedOffline: true });
      expect(coordinator.executeWrite).not.toHaveBeenCalled();
      expect(syncService.postReplaceItems).not.toHaveBeenCalled();
      expect(deliveryRepo.replaceItems).toHaveBeenCalledWith(
        'local-uuid', [jasmine.objectContaining({ id: 'i1' })], 10000, undefined);
      expect(deliveryRepo.markItemsPending).not.toHaveBeenCalled();
    });

    it('queues the edit of a synced order when the server cannot be reached', async () => {
      const deliveryRepo = TestBed.inject(TontineDeliveryRepository) as any;
      const syncService = TestBed.inject(TontineDeliverySyncService) as any;

      const result = await service.replaceDeliveryItemsWithMode(
        { id: '55' } as any, lines, { plannedDeliveryDate: '2026-12-20' });

      expect(result).toEqual({ total: 10000, savedOffline: true });
      expect(syncService.postReplaceItems).not.toHaveBeenCalled();
      expect(deliveryRepo.replaceItems).toHaveBeenCalledWith(
        '55', jasmine.any(Array), 10000, { plannedDeliveryDate: '2026-12-20' });
      expect(deliveryRepo.markItemsPending).toHaveBeenCalledWith('55');
    });

    it('sends the edit of a synced order and keeps the server total when online', async () => {
      const deliveryRepo = TestBed.inject(TontineDeliveryRepository) as any;
      const syncService = TestBed.inject(TontineDeliverySyncService) as any;
      coordinator.executeWrite.and.callFake(async (options) => ({
        data: await options.saveOnline(),
        mode: 'online' as const
      }));
      syncService.postReplaceItems.and.resolveTo({ id: 55, totalAmount: 10500 });

      const result = await service.replaceDeliveryItemsWithMode({ id: '55' } as any, lines);

      expect(result).toEqual({ total: 10500, savedOffline: false });
      expect(deliveryRepo.replaceItems).toHaveBeenCalledWith('55', jasmine.any(Array), 10500, undefined);
      expect(deliveryRepo.markItemsSynced).toHaveBeenCalledWith('55');
      expect(deliveryRepo.markItemsPending).not.toHaveBeenCalled();
    });

    it('refuses an order emptied of all its articles', async () => {
      await expectAsync(service.replaceDeliveryItemsWithMode({ id: '55' } as any, [{ ...lines[1] }]))
        .toBeRejectedWithError('La commande doit contenir au moins un article.');
    });

    it('sends pending items before delivering online, so the order is not delivered with its old content', async () => {
      const deliveryRepo = TestBed.inject(TontineDeliveryRepository) as any;
      const syncService = TestBed.inject(TontineDeliverySyncService) as any;
      coordinator.executeWrite.and.callFake(async (options) => ({
        data: await options.saveOnline(),
        mode: 'online' as const
      }));
      deliveryRepo.findById.and.resolveTo({ id: '55', needsItemsSync: 1, plannedDeliveryDate: '2026-12-20' });
      deliveryRepo.getItems.and.resolveTo([{ id: 'i1', articleId: '7', quantity: 2 }]);
      const order: string[] = [];
      syncService.postReplaceItems.and.callFake(async () => { order.push('items'); return { id: 55 }; });
      syncService.postMarkDelivered.and.callFake(async () => { order.push('deliver'); return { id: 55 }; });

      const saved = await service.markDeliveryAsDelivered({
        delivery: { id: '55', tontineMemberId: 'm1', status: 'PENDING', isSync: true, isLocal: false, items: [] } as any,
        member: { id: 'm1' } as any,
        stockUpdates: []
      });

      expect(order).toEqual(['items', 'deliver']);
      expect(syncService.postReplaceItems).toHaveBeenCalledWith('55', jasmine.any(Array), { plannedDeliveryDate: '2026-12-20' });
      expect(saved.needsItemsSync).toBeFalse();
    });

    it('keeps the pending items flag when the order is delivered offline', async () => {
      const deliveryRepo = TestBed.inject(TontineDeliveryRepository) as any;
      deliveryRepo.findById.and.resolveTo({ id: '55', needsItemsSync: 1 });

      const saved = await service.markDeliveryAsDelivered({
        delivery: { id: '55', tontineMemberId: 'm1', status: 'PENDING', isSync: true, isLocal: false, items: [] } as any,
        member: { id: 'm1' } as any,
        stockUpdates: []
      });

      expect(saved.needsItemsSync).toBeTrue();
      expect(saved.needsDeliverSync).toBeTrue();
      expect(deliveryRepo.saveAll).toHaveBeenCalledWith([jasmine.objectContaining({ needsItemsSync: true })]);
    });
  });
});
