import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { describe, expect, it, vi, beforeEach, afterEach } from 'vitest';
import { RmHubApiService } from './rm-hub-api.service';
import { RmSyncV2BridgeService } from './rm-sync-v2-bridge.service';

describe('RmHubApiService', () => {
  let service: RmHubApiService;
  let httpMock: HttpTestingController;
  let bridgeMock: { enqueueAndTryPush: ReturnType<typeof vi.fn> };

  beforeEach(() => {
    bridgeMock = {
      enqueueAndTryPush: vi.fn().mockResolvedValue({ status: 'offline', mutationId: 'm1' }),
    };
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        RmHubApiService,
        { provide: RmSyncV2BridgeService, useValue: bridgeMock },
      ],
    });
    service = TestBed.inject(RmHubApiService);
    httpMock = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    httpMock.verify();
  });

  it('enqueues field visit through Sync v2 bridge offline-first', async () => {
    const res = await service.recordFieldVisitOfflineFirst('visit_1', {
      creditId: 42,
      channel: 'FIELD_VISIT',
      outcome: 'PROMISE_TO_PAY',
      promisedAmount: 10000,
      promiseDueDate: '2027-01-05',
    });

    expect(res.status).toBe('offline');
    expect(bridgeMock.enqueueAndTryPush).toHaveBeenCalledWith(
      expect.objectContaining({ aggregateType: 'RM_FIELD_VISIT', localId: 'visit_1' })
    );
  });

  it('enqueues cash remittance through Sync v2 so an offline bordereau stays on the phone', async () => {
    const res = await service.submitCashRemittance(15000, 'fin de tournée');
    expect(res.status).toBe('offline');
    expect(bridgeMock.enqueueAndTryPush).toHaveBeenCalledWith(
      expect.objectContaining({ aggregateType: 'RM_CASH_REMITTANCE', operation: 'SUBMIT' })
    );
  });

  it('enqueues tontine enrolment through Sync v2', async () => {
    await service.createTontineEnrolment({
      clientId: 9,
      commercialUsername: 'COM001',
      dailyStake: 200,
    });
    expect(bridgeMock.enqueueAndTryPush).toHaveBeenCalledWith(
      expect.objectContaining({ aggregateType: 'RM_TONTINE_ENROL', operation: 'CREATE' })
    );
  });

  it('loads pending cash balance from /v2/recovery/remittances/pending-balance', () => {
    let cash: unknown;
    service.getPendingCash().subscribe((c) => (cash = c));

    const req = httpMock.expectOne((r) => r.url.endsWith('/v2/recovery/remittances/pending-balance'));
    expect(req.request.method).toBe('GET');
    req.flush({ data: { recoveryManagerUsername: 'recov001', operationsCount: 2, totalCashInHand: 15000, byCommercial: [], operations: [] } });

    expect(cash).toMatchObject({ totalCashInHand: 15000, operationsCount: 2 });
  });
});
