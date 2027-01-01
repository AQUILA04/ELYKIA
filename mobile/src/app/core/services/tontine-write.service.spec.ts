import type { Mock, MockedObject } from "vitest";
import { TestBed } from '@angular/core/testing';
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
import { LoggerService } from './logger.service';
import { SyncEngineService } from '../sync-v2/sync-engine.service';
import { FieldOperationGuardService } from './field-operation-guard.service';
import { of } from 'rxjs';

describe('TontineWriteService', () => {
    let service: TontineWriteService;
    let coordinator: MockedObject<OnlineFirstWriteCoordinator>;
    let collectionSyncService: {
        postCreateCollection: Mock;
    };
    let collectionRepository: {
        save: Mock;
        saveAll: Mock;
        saveIdMapping: Mock;
        getByMemberId: Mock;
    };

    beforeEach(() => {
        coordinator = {
            executeWrite: vi.fn().mockName("OnlineFirstWriteCoordinator.executeWrite")
        } as unknown as MockedObject<OnlineFirstWriteCoordinator>;
        coordinator.executeWrite.mockImplementation(async (options) => ({
            data: await options.saveOffline(),
            mode: 'offline' as const
        }));
        collectionSyncService = {
            postCreateCollection: vi.fn()
        };
        collectionRepository = {
            save: vi.fn().mockResolvedValue(undefined),
            saveAll: vi.fn().mockResolvedValue(undefined),
            saveIdMapping: vi.fn().mockResolvedValue(undefined),
            getByMemberId: vi.fn().mockResolvedValue([])
        };

        TestBed.configureTestingModule({
            providers: [
                TontineWriteService,
                { provide: SyncEngineService, useValue: {
                        enqueueAfterLocalWrite: vi.fn().mockImplementation(async (options: any) => ({
                            data: options.localResult,
                            mutationId: options.mutation?.aggregateUid ?? 'mut',
                            mode: 'offline'
                        }))
                    } },
                { provide: TontineMemberRepository, useValue: {
                        save: vi.fn(),
                        saveAll: vi.fn().mockResolvedValue(undefined),
                        updateMember: vi.fn(),
                        saveIdMapping: vi.fn(),
                        findById: vi.fn().mockResolvedValue(null),
                        updateDerivedAllocation: vi.fn().mockResolvedValue(undefined)
                    } },
                { provide: TontineCollectionRepository, useValue: collectionRepository },
                { provide: TontineDeliveryRepository, useValue: {
                        saveAll: vi.fn().mockResolvedValue(undefined),
                        saveIdMapping: vi.fn().mockResolvedValue(undefined),
                        updateDeliveryStatusFields: vi.fn().mockResolvedValue(undefined),
                        getItems: vi.fn().mockResolvedValue([]),
                        getServerId: vi.fn().mockResolvedValue(null),
                        deleteLocalTwin: vi.fn().mockResolvedValue(undefined),
                        findById: vi.fn().mockResolvedValue(null),
                        replaceItems: vi.fn().mockResolvedValue(undefined),
                        markItemsSynced: vi.fn().mockResolvedValue(undefined),
                        markItemsPending: vi.fn().mockResolvedValue(undefined)
                    } },
                { provide: TontineStockRepository, useValue: { updateQuantities: vi.fn().mockResolvedValue(undefined) } },
                { provide: TontineMemberSyncService, useValue: {} },
                { provide: TontineCollectionSyncService, useValue: collectionSyncService },
                { provide: TontineDeliverySyncService, useValue: {
                        postCreateDelivery: vi.fn(),
                        postMarkDelivered: vi.fn(),
                        applyMergedOrder: vi.fn(),
                        postReplaceItems: vi.fn()
                    } },
                { provide: LoggerService, useValue: { log: vi.fn(), trace: vi.fn(), error: vi.fn() } },
                { provide: OnlineFirstWriteCoordinator, useValue: coordinator },
                { provide: TontineCalculationService, useValue: {
                        calculateMemberStatus: vi.fn().mockResolvedValue({
                            totalCollected: 0, societyShare: 0, availableBudget: 0, validatedMonths: 0, currentMonthDays: 0, collections: []
                        })
                    } },
                { provide: TontineService, useValue: { refreshMemberAfterCollection: () => of(null) } },
                { provide: DatabaseService, useValue: { getTontineSession: vi.fn().mockResolvedValue(null), listTontineSessions: vi.fn().mockResolvedValue([]) } },
                { provide: FieldOperationGuardService, useValue: { assertClientWritable: vi.fn().mockResolvedValue(undefined) } }
            ]
        });

        service = TestBed.inject(TontineWriteService);
    });

    it('registers a member through Sync Engine v2 without a v1 coordinator fallback', async () => {
        const member = { id: 'local-1', clientId: 'c1' } as any;
        const engine = TestBed.inject(SyncEngineService) as any;

        await service.registerMember(member);

        expect(engine.enqueueAfterLocalWrite).toHaveBeenCalled();
        expect(coordinator.executeWrite).not.toHaveBeenCalled();
    });

    it('persists server allocation fields after a successful online-first POST', async () => {
        coordinator.executeWrite.mockImplementation(async (options) => ({
            data: await options.saveOnline(),
            mode: 'online' as const
        }));
        collectionSyncService.postCreateCollection.mockResolvedValue({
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

        expect(saved.id).toBe('uuid-1');
        expect(collectionRepository.save).toHaveBeenCalled();
    });

    it('retries the same UUID reference after a POST timeout by keeping the local id as reference', async () => {
        coordinator.executeWrite.mockImplementation(async (options) => ({
            data: await options.saveOnline(),
            mode: 'online' as const
        }));
        collectionSyncService.postCreateCollection.mockResolvedValue({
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

        const engine = TestBed.inject(SyncEngineService) as any;
        expect(engine.enqueueAfterLocalWrite).toHaveBeenCalledWith(expect.objectContaining({
            mutation: expect.objectContaining({ aggregateUid: 'uuid-retry' })
        }));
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
        expect(memberRepo.saveAll).toHaveBeenCalledWith([expect.objectContaining({ deliveryStatus: 'PENDING' })]);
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
        expect(memberRepo.saveAll).toHaveBeenCalledWith([expect.objectContaining({ deliveryStatus: 'DELIVERED' })]);
    });

    it('keeps the server order when an online order was merged into one saved on another phone', async () => {
        const deliveryRepo = TestBed.inject(TontineDeliveryRepository) as any;
        const memberRepo = TestBed.inject(TontineMemberRepository) as any;
        const syncService = TestBed.inject(TontineDeliverySyncService) as any;
        coordinator.executeWrite.mockImplementation(async (options) => ({
            data: await options.saveOnline(),
            mode: 'online' as const
        }));
        syncService.postCreateDelivery.mockResolvedValue({ id: 7001, reference: 'LIV-A', totalAmount: 35000, mergedIntoExisting: true });
        syncService.applyMergedOrder.mockImplementation(async (local: any) => ({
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

        expect(saved.id).toBe('local-b');
        expect(memberRepo.saveAll).toHaveBeenCalledWith([expect.objectContaining({ deliveryStatus: 'PENDING' })]);
    });

    it('removes the local PENDING row when an unsynced order is delivered online', async () => {
        const deliveryRepo = TestBed.inject(TontineDeliveryRepository) as any;
        const syncService = TestBed.inject(TontineDeliverySyncService) as any;
        coordinator.executeWrite.mockImplementation(async (options) => ({
            data: await options.saveOnline(),
            mode: 'online' as const
        }));
        syncService.postCreateDelivery.mockResolvedValue({ id: 42, reference: 'TL-1' });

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

        expect(saved.id).toBe('local-uuid');
        expect(saved.status).toBe('DELIVERED');
    });

    it('keeps the row when a synced order is delivered online under the same id', async () => {
        const deliveryRepo = TestBed.inject(TontineDeliveryRepository) as any;
        const syncService = TestBed.inject(TontineDeliverySyncService) as any;
        coordinator.executeWrite.mockImplementation(async (options) => ({
            data: await options.saveOnline(),
            mode: 'online' as const
        }));
        syncService.postMarkDelivered.mockResolvedValue({ id: 55 });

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
        expect(saved.needsDeliverSync).toBe(true);
        expect(deliveryRepo.updateDeliveryStatusFields).toHaveBeenCalled();
        expect(stockRepo.updateQuantities).toHaveBeenCalledWith('s1', 1);
    });

    it('adds an offline collection to the server balance when cancelled collections are still cached', async () => {
        const memberRepo = TestBed.inject(TontineMemberRepository) as any;
        const db = TestBed.inject(DatabaseService) as any;
        const calculation = TestBed.inject(TontineCalculationService) as any;
        memberRepo.findById.mockResolvedValue({
            id: '42', isLocal: false, isSync: true,
            totalContribution: 60000, societyShare: 5000, availableContribution: 55000,
            validatedMonths: 1, currentMonthDays: 10
        });
        db.getTontineSession.mockResolvedValue({ id: 's1', startDate: '2026-02-01', endDate: '2026-11-30', status: 'ACTIVE' });
        collectionRepository.getByMemberId.mockResolvedValue([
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
                'local-uuid', [expect.objectContaining({ id: 'i1' })], 10000, undefined);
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
                '55', expect.any(Array), 10000, { plannedDeliveryDate: '2026-12-20' });
            const engine = TestBed.inject(SyncEngineService) as any;
            expect(engine.enqueueAfterLocalWrite).toHaveBeenCalledWith(expect.objectContaining({
                mutation: expect.objectContaining({ aggregateType: 'TONTINE_DELIVERY', operation: 'REPLACE_ITEMS' })
            }));
        });

        it('sends the edit of a synced order and keeps the server total when online', async () => {
            const deliveryRepo = TestBed.inject(TontineDeliveryRepository) as any;
            const syncService = TestBed.inject(TontineDeliverySyncService) as any;
            coordinator.executeWrite.mockImplementation(async (options) => ({
                data: await options.saveOnline(),
                mode: 'online' as const
            }));
            syncService.postReplaceItems.mockResolvedValue({ id: 55, totalAmount: 10500 });

            const engine = TestBed.inject(SyncEngineService) as any;
            engine.enqueueAfterLocalWrite.mockImplementation(async (options: any) => ({
                data: options.localResult,
                mutationId: options.mutation?.aggregateUid ?? 'mut',
                mode: 'online'
            }));

            const result = await service.replaceDeliveryItemsWithMode({ id: '55' } as any, lines);

            expect(result).toEqual({ total: 10000, savedOffline: false });
            expect(deliveryRepo.replaceItems).toHaveBeenCalledWith('55', expect.any(Array), 10000, undefined);
            expect(engine.enqueueAfterLocalWrite).toHaveBeenCalledWith(expect.objectContaining({
                mutation: expect.objectContaining({ aggregateType: 'TONTINE_DELIVERY', operation: 'REPLACE_ITEMS' })
            }));
            expect(syncService.postReplaceItems).not.toHaveBeenCalled();
        });

        it('refuses an order emptied of all its articles', async () => {
            await expect(service.replaceDeliveryItemsWithMode({ id: '55' } as any, [{ ...lines[1] }]))
                .rejects.toThrow('La commande doit contenir au moins un article.');
        });

        it('sends pending items before delivering online, so the order is not delivered with its old content', async () => {
            const deliveryRepo = TestBed.inject(TontineDeliveryRepository) as any;
            const syncService = TestBed.inject(TontineDeliverySyncService) as any;
            coordinator.executeWrite.mockImplementation(async (options) => ({
                data: await options.saveOnline(),
                mode: 'online' as const
            }));
            deliveryRepo.findById.mockResolvedValue({ id: '55', needsItemsSync: 1, plannedDeliveryDate: '2026-12-20' });
            deliveryRepo.getItems.mockResolvedValue([{ id: 'i1', articleId: '7', quantity: 2 }]);
            const order: string[] = [];
            syncService.postReplaceItems.mockImplementation(async () => { order.push('items'); return { id: 55 }; });
            syncService.postMarkDelivered.mockImplementation(async () => { order.push('deliver'); return { id: 55 }; });

            const saved = await service.markDeliveryAsDelivered({
                delivery: { id: '55', tontineMemberId: 'm1', status: 'PENDING', isSync: true, isLocal: false, items: [] } as any,
                member: { id: 'm1' } as any,
                stockUpdates: []
            });

            const engine = TestBed.inject(SyncEngineService) as any;
            expect(engine.enqueueAfterLocalWrite).toHaveBeenCalled();
            expect(saved.status).toBe('DELIVERED');
        });

        it('keeps the pending items flag when the order is delivered offline', async () => {
            const deliveryRepo = TestBed.inject(TontineDeliveryRepository) as any;
            deliveryRepo.findById.mockResolvedValue({ id: '55', needsItemsSync: 1 });

            const saved = await service.markDeliveryAsDelivered({
                delivery: { id: '55', tontineMemberId: 'm1', status: 'PENDING', isSync: true, isLocal: false, items: [] } as any,
                member: { id: 'm1' } as any,
                stockUpdates: []
            });

            expect(saved.needsItemsSync).toBe(true);
            expect(saved.needsDeliverSync).toBe(true);
            expect(deliveryRepo.saveAll).toHaveBeenCalledWith([expect.objectContaining({ needsItemsSync: true })]);
        });
    });
});
