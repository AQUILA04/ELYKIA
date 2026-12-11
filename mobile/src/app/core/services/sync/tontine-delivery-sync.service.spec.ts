import { TestBed, fakeAsync, flushMicrotasks } from '@angular/core/testing';
import { LoggerService } from '../logger.service';
import { HttpClientTestingModule, HttpTestingController } from '@angular/common/http/testing';
import { TontineDeliverySyncService } from './tontine-delivery-sync.service';
import { TontineDeliveryRepository } from '../../repositories/tontine-delivery.repository';
import { TontineCollectionRepository } from '../../repositories/tontine-collection.repository';
import { TontineCollectionSyncService } from './tontine-collection-sync.service';
import { AuthService } from '../auth.service';
import { SyncErrorService } from '../sync-error.service';
import { environment } from 'src/environments/environment';
import { TontineDelivery } from '../../../models/tontine.model';

describe('TontineDeliverySyncService', () => {
  let service: TontineDeliverySyncService;
  let httpMock: HttpTestingController;
  let repository: jasmine.SpyObj<TontineDeliveryRepository>;
  let collections: jasmine.SpyObj<TontineCollectionRepository>;
  let collectionSync: jasmine.SpyObj<TontineCollectionSyncService>;

  const baseDelivery = (overrides: Partial<TontineDelivery> = {}): TontineDelivery => ({
    id: 'local-d1',
    tontineMemberId: 'local-m1',
    commercialUsername: 'COM002',
    requestDate: '2026-09-17T10:00:00.000Z',
    deliveryDate: '2026-09-17T10:00:00.000Z',
    status: 'PENDING',
    totalAmount: 5000,
    isLocal: true,
    isSync: false,
    needsDeliverSync: false,
    items: [
      {
        id: 'item-1',
        tontineDeliveryId: 'local-d1',
        articleId: '11',
        quantity: 1,
        unitPrice: 5000,
        totalPrice: 5000
      }
    ],
    ...overrides
  });

  beforeEach(() => {
    repository = jasmine.createSpyObj('TontineDeliveryRepository', [
      'getServerId',
      'saveIdMapping',
      'markAsSynced',
      'markDeliverSynced',
      'markItemsSynced',
      'getItems',
      'findUnsynced',
      'purgeSyncedOrphans',
      'purgePhantomDeliveries',
      'saveAll',
      'replaceItems',
      'deleteLocalTwin',
      'setStatus'
    ]);
    repository.setStatus.and.resolveTo();
    repository.saveAll.and.resolveTo();
    repository.replaceItems.and.resolveTo();
    repository.deleteLocalTwin.and.resolveTo();
    repository.getServerId.and.callFake(async (localId: string, entityType: string) => {
      if (entityType === 'tontine-member') {
        return '42';
      }
      if (entityType === 'tontine-delivery') {
        return '9001';
      }
      return null;
    });
    repository.saveIdMapping.and.resolveTo();
    repository.markAsSynced.and.resolveTo();
    repository.markDeliverSynced.and.resolveTo();
    repository.markItemsSynced.and.resolveTo();
    repository.getItems.and.resolveTo([]);
    repository.findUnsynced.and.resolveTo([]);
    repository.purgeSyncedOrphans.and.resolveTo(0);
    repository.purgePhantomDeliveries.and.resolveTo(0);
    collections = jasmine.createSpyObj('TontineCollectionRepository', ['getByMemberId']);
    collections.getByMemberId.and.resolveTo([]);
    collectionSync = jasmine.createSpyObj('TontineCollectionSyncService', ['syncSingle']);
    collectionSync.syncSingle.and.resolveTo({} as never);

    TestBed.configureTestingModule({
      imports: [HttpClientTestingModule],
      providers: [
        TontineDeliverySyncService,
        { provide: TontineDeliveryRepository, useValue: repository },
        { provide: TontineCollectionRepository, useValue: collections },
        { provide: TontineCollectionSyncService, useValue: collectionSync },
        { provide: AuthService, useValue: { currentUser: { username: 'COM002', accessToken: 't' } } },
        { provide: SyncErrorService, useValue: { logSyncError: jasmine.createSpy('logSyncError') } },
        { provide: LoggerService, useValue: { log: jasmine.createSpy('log'), trace: jasmine.createSpy('trace'), error: jasmine.createSpy('error') } }
      ]
    });

    service = TestBed.inject(TontineDeliverySyncService);
    httpMock = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    httpMock.verify();
  });

  it('posts PENDING/VALIDATED orders to POST /deliveries (no stock distribute)', fakeAsync(() => {
    const delivery = baseDelivery({ status: 'PENDING' });

    service.syncSingle(delivery).then(() => undefined);
    flushMicrotasks();

    const req = httpMock.expectOne(`${environment.apiUrl}/api/v1/tontines/deliveries`);
    expect(req.request.method).toBe('POST');
    expect(req.request.body.tontineMemberId).toBe(42);
    expect(req.request.body.items.length).toBe(1);

    req.flush({
      data: {
        id: 9001,
        tontineMemberId: 42,
        status: 'PENDING',
        deliveryStatus: 'PENDING',
        totalAmount: 5000,
        requestDate: delivery.requestDate,
        deliveryDate: delivery.deliveryDate
      }
    });
    flushMicrotasks();

    expect(repository.saveIdMapping).toHaveBeenCalledWith('local-d1', '9001', 'tontine-delivery');
    expect(repository.markAsSynced).toHaveBeenCalledWith('local-d1', '9001');
    expect(repository.markDeliverSynced).not.toHaveBeenCalled();
  }));

  it('sends the linked top-up so the server ceiling counts it even if the collection is not synced yet', fakeAsync(() => {
    collections.getByMemberId.and.resolveTo([{
      id: 'c1',
      tontineMemberId: 'local-m1',
      amount: 31000,
      collectionDate: '2026-12-11T10:00:00.000Z',
      isLocal: true,
      isSync: false,
      isDeliveryCollection: true,
      linkedDeliveryReference: 'LIV-TOPUP'
    }]);
    const delivery = baseDelivery({ status: 'PENDING', reference: 'LIV-TOPUP', totalAmount: 36000 });

    service.syncSingle(delivery).then(() => undefined);
    flushMicrotasks();

    const req = httpMock.expectOne(`${environment.apiUrl}/api/v1/tontines/deliveries`);
    expect(req.request.body.declaredDeliveryTopUp).toBe(31000);
    req.flush({
      data: {
        id: 9002,
        status: 'PENDING',
        deliveryStatus: 'PENDING',
        totalAmount: 36000,
        requestDate: delivery.requestDate
      }
    });
    flushMicrotasks();
  }));

  it('sends the member collections, linked top-up first, and only then the order', fakeAsync(() => {
    const sent: string[] = [];
    collectionSync.syncSingle.and.callFake(async (collection: { id: string }) => {
      sent.push(collection.id);
      return {} as never;
    });
    collections.getByMemberId.and.resolveTo([
      {
        id: 'cotisation',
        tontineMemberId: 'local-m1',
        amount: 5000,
        collectionDate: '2026-12-11T08:00:00.000Z',
        isLocal: true,
        isSync: false,
        isDeliveryCollection: false
      },
      {
        id: 'complement',
        tontineMemberId: 'local-m1',
        amount: 500,
        collectionDate: '2026-12-11T09:00:00.000Z',
        isLocal: true,
        isSync: false,
        isDeliveryCollection: true,
        linkedDeliveryReference: 'LIV-2026-12-8BEB529A'
      }
    ]);
    const delivery = baseDelivery({
      reference: 'LIV-2026-12-8BEB529A',
      totalAmount: 61000,
      status: 'PENDING'
    });

    service.syncSingle(delivery).then(() => undefined);
    flushMicrotasks();

    expect(sent).toEqual(['complement', 'cotisation']);
    const req = httpMock.expectOne(`${environment.apiUrl}/api/v1/tontines/deliveries`);
    req.flush({
      data: {
        id: 9003,
        status: 'PENDING',
        deliveryStatus: 'PENDING',
        totalAmount: 61000,
        requestDate: delivery.requestDate
      }
    });
    flushMicrotasks();
  }));

  it('keeps the order pending when a linked top-up cannot be sent', fakeAsync(() => {
    collectionSync.syncSingle.and.rejectWith(new Error('réseau'));
    collections.getByMemberId.and.resolveTo([{
      id: 'complement',
      tontineMemberId: 'local-m1',
      amount: 500,
      collectionDate: '2026-12-11T09:00:00.000Z',
      isLocal: true,
      isSync: false,
      isDeliveryCollection: true,
      linkedDeliveryReference: 'LIV-2026-12-8BEB529A'
    }]);
    const delivery = baseDelivery({ reference: 'LIV-2026-12-8BEB529A', totalAmount: 61000 });
    let caught: Error | undefined;

    service.syncSingle(delivery).catch(error => caught = error);
    flushMicrotasks();

    httpMock.expectNone(`${environment.apiUrl}/api/v1/tontines/deliveries`);
    expect(caught?.message).toContain('reste en attente');
    expect(caught?.message).not.toContain('plafond');
    expect(repository.markAsSynced).not.toHaveBeenCalled();
  }));

  it('replaces the local order by the server order when the server merged it into an existing one', fakeAsync(() => {
    const delivery = baseDelivery({ status: 'PENDING', reference: 'LIV-B' });

    service.syncSingle(delivery).then(() => undefined);
    flushMicrotasks();

    const req = httpMock.expectOne(`${environment.apiUrl}/api/v1/tontines/deliveries`);
    req.flush({
      data: {
        id: 7001,
        tontineMemberId: 42,
        reference: 'LIV-A',
        deliveryStatus: 'PENDING',
        totalAmount: 35000,
        requestDate: '2026-11-02T09:00:00',
        mergedIntoExisting: true,
        items: [
          { articleId: 5, quantity: 1, unitPrice: 30000, totalPrice: 30000, articleName: 'Huile' },
          { articleId: 11, quantity: 1, unitPrice: 5000, totalPrice: 5000, articleName: 'Riz' }
        ]
      }
    });
    flushMicrotasks();

    expect(repository.saveIdMapping).toHaveBeenCalledWith('local-d1', '7001', 'tontine-delivery');
    expect(repository.saveAll).toHaveBeenCalledWith([jasmine.objectContaining({
      id: '7001',
      reference: 'LIV-A',
      totalAmount: 35000,
      status: 'PENDING',
      isSync: true,
      isLocal: false
    })]);
    const [deliveryId, items, total] = repository.replaceItems.calls.mostRecent().args;
    expect(deliveryId).toBe('7001');
    expect(items.length).toBe(2);
    expect(items[0].tontineDeliveryId).toBe('7001');
    expect(total).toBe(35000);
    expect(repository.deleteLocalTwin).toHaveBeenCalledWith('local-d1');
    // La ligne locale n'est pas renommée : une ligne 7001 peut déjà exister sur ce téléphone.
    expect(repository.markAsSynced).not.toHaveBeenCalled();
  }));

  it('takes the VALIDATED status when the server validates orders automatically', fakeAsync(() => {
    const delivery = baseDelivery({ status: 'PENDING' });

    service.syncSingle(delivery).then(() => undefined);
    flushMicrotasks();
    httpMock.expectOne(`${environment.apiUrl}/api/v1/tontines/deliveries`).flush({
      data: { id: 9003, tontineMemberId: 42, status: 'VALIDATED', deliveryStatus: 'VALIDATED', totalAmount: 5000 }
    });
    flushMicrotasks();

    expect(repository.markAsSynced).toHaveBeenCalledWith('local-d1', '9003');
    expect(repository.setStatus).toHaveBeenCalledWith('9003', 'VALIDATED');
  }));

  it('keeps the order pending when the server leaves it pending', fakeAsync(() => {
    const delivery = baseDelivery({ status: 'PENDING' });

    service.syncSingle(delivery).then(() => undefined);
    flushMicrotasks();
    httpMock.expectOne(`${environment.apiUrl}/api/v1/tontines/deliveries`).flush({
      data: { id: 9004, tontineMemberId: 42, status: 'PENDING', deliveryStatus: 'PENDING', totalAmount: 5000 }
    });
    flushMicrotasks();

    expect(repository.setStatus).not.toHaveBeenCalled();
  }));

  it('sends the planned delivery date with the order', fakeAsync(() => {
    const delivery = baseDelivery({ status: 'PENDING', plannedDeliveryDate: '2026-12-15' });

    service.syncSingle(delivery).then(() => undefined);
    flushMicrotasks();
    const req = httpMock.expectOne(`${environment.apiUrl}/api/v1/tontines/deliveries`);
    expect(req.request.body.plannedDeliveryDate).toBe('2026-12-15');
    req.flush({ data: { id: 9005, tontineMemberId: 42, status: 'PENDING', deliveryStatus: 'PENDING', totalAmount: 5000 } });
    flushMicrotasks();
  }));

  it('posts DELIVERED direct creation to POST /deliveries/distribute', fakeAsync(() => {
    const delivery = baseDelivery({ status: 'DELIVERED' });

    service.syncSingle(delivery).then(() => undefined);
    flushMicrotasks();

    const req = httpMock.expectOne(`${environment.apiUrl}/api/v1/tontines/deliveries/distribute`);
    expect(req.request.method).toBe('POST');

    req.flush({
      data: {
        id: 9002,
        tontineMemberId: 42,
        status: 'DELIVERED',
        deliveryStatus: 'DELIVERED',
        totalAmount: 5000
      }
    });
    flushMicrotasks();

    expect(repository.markAsSynced).toHaveBeenCalledWith('local-d1', '9002');
  }));

  it('patches needsDeliverSync orders via PATCH /deliveries/{id}/deliver', fakeAsync(() => {
    const delivery = baseDelivery({
      id: 'local-synced',
      status: 'DELIVERED',
      isSync: true,
      isLocal: false,
      needsDeliverSync: true
    });

    service.syncSingle(delivery).then(() => undefined);
    flushMicrotasks();

    const req = httpMock.expectOne(`${environment.apiUrl}/api/v1/tontines/deliveries/9001/deliver`);
    expect(req.request.method).toBe('PATCH');

    req.flush({
      data: {
        id: 9001,
        status: 'DELIVERED',
        deliveryStatus: 'DELIVERED',
        deliveryDate: '2026-09-18T12:00:00.000Z'
      }
    });
    flushMicrotasks();

    expect(repository.markDeliverSynced).toHaveBeenCalledWith('local-synced');
    expect(repository.markAsSynced).not.toHaveBeenCalled();
  }));

  it('posts VALIDATED orders to POST /deliveries like PENDING', fakeAsync(() => {
    const delivery = baseDelivery({ status: 'VALIDATED' });

    service.syncSingle(delivery).then(() => undefined);
    flushMicrotasks();

    const req = httpMock.expectOne(`${environment.apiUrl}/api/v1/tontines/deliveries`);
    expect(req.request.method).toBe('POST');
    req.flush({ data: { id: 9003, status: 'VALIDATED', deliveryStatus: 'VALIDATED' } });
    flushMicrotasks();

    expect(repository.markAsSynced).toHaveBeenCalledWith('local-d1', '9003');
  }));

  it('uses numeric delivery id for mark-delivered without mapping lookup', fakeAsync(() => {
    const delivery = baseDelivery({
      id: '9009',
      status: 'DELIVERED',
      isSync: true,
      needsDeliverSync: true
    });

    service.syncSingle(delivery).then(() => undefined);
    flushMicrotasks();

    const req = httpMock.expectOne(`${environment.apiUrl}/api/v1/tontines/deliveries/9009/deliver`);
    expect(req.request.method).toBe('PATCH');
    req.flush({ data: { id: 9009, status: 'DELIVERED', deliveryStatus: 'DELIVERED' } });
    flushMicrotasks();

    expect(repository.getServerId).not.toHaveBeenCalledWith('9009', 'tontine-delivery');
    expect(repository.markDeliverSynced).toHaveBeenCalledWith('9009');
  }));

  it('sends the items edited offline with PUT /items, then clears the flag', fakeAsync(() => {
    repository.getItems.and.resolveTo([
      { id: 'i1', tontineDeliveryId: '9009', articleId: '11', quantity: 3, unitPrice: 5000, totalPrice: 15000 }
    ] as any);
    const delivery = baseDelivery({
      id: '9009', status: 'PENDING', isSync: true, isLocal: false,
      needsItemsSync: true, plannedDeliveryDate: '2026-12-20'
    });

    service.syncSingle(delivery).then(() => undefined);
    flushMicrotasks();

    const req = httpMock.expectOne(`${environment.apiUrl}/api/v1/tontines/deliveries/9009/items`);
    expect(req.request.method).toBe('PUT');
    expect(req.request.body.items[0].articleId).toBe(11);
    expect(req.request.body.items[0].quantity).toBe(3);
    expect(req.request.body.plannedDeliveryDate).toBe('2026-12-20');
    req.flush({ data: { id: 9009, status: 'PENDING', totalAmount: 15000 } });
    flushMicrotasks();

    expect(repository.markItemsSynced).toHaveBeenCalledWith('9009');
    expect(repository.markDeliverSynced).not.toHaveBeenCalled();
  }));

  it('sends offline-edited items before the offline delivery of the same order', fakeAsync(() => {
    const delivery = baseDelivery({
      id: '9009', status: 'DELIVERED', isSync: true, isLocal: false,
      needsItemsSync: true, needsDeliverSync: true
    });

    service.syncSingle(delivery).then(() => undefined);
    flushMicrotasks();

    const items = httpMock.expectOne(`${environment.apiUrl}/api/v1/tontines/deliveries/9009/items`);
    expect(items.request.method).toBe('PUT');
    items.flush({ data: { id: 9009, status: 'PENDING' } });
    flushMicrotasks();

    const deliver = httpMock.expectOne(`${environment.apiUrl}/api/v1/tontines/deliveries/9009/deliver`);
    expect(deliver.request.method).toBe('PATCH');
    deliver.flush({ data: { id: 9009, status: 'DELIVERED', deliveryStatus: 'DELIVERED' } });
    flushMicrotasks();

    expect(repository.markItemsSynced).toHaveBeenCalledWith('9009');
    expect(repository.markDeliverSynced).toHaveBeenCalledWith('9009');
  }));

  it('forwards the date filter to findUnsynced and syncs every row the repository returns', fakeAsync(() => {
    const dateFilter = { startDate: '2026-10-01', endDate: '2026-10-22' };
    const delivery = baseDelivery({
      requestDate: '2020-01-01T00:00:00.000Z',
      deliveryDate: '2020-01-01T00:00:00.000Z'
    });
    repository.findUnsynced.and.resolveTo([delivery]);

    service.syncBatch(50, dateFilter).then(() => undefined);
    flushMicrotasks();

    expect(repository.findUnsynced).toHaveBeenCalledWith('COM002', 50, 0, dateFilter);

    const req = httpMock.expectOne(`${environment.apiUrl}/api/v1/tontines/deliveries`);
    expect(req.request.method).toBe('POST');
    req.flush({ data: { id: 9001, status: 'PENDING', deliveryStatus: 'PENDING' } });
    flushMicrotasks();

    expect(repository.markAsSynced).toHaveBeenCalledWith('local-d1', '9001');
  }));
});
